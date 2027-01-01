import { useEffect, useRef, useState } from 'react';
import Editor from '@monaco-editor/react';
import * as Y from 'yjs';
import { WebsocketProvider } from 'y-websocket';
import { apiRequest, encodePath } from '../lib/config.js';
import { ensurePyodide } from '../lib/pyodide.js';
import InviteModal from './InviteModal.jsx';

function flattenTree(nodes = []) {
  const out = [];
  nodes.forEach((node) => {
    out.push(node);
    if (node.type === 'directory' && node.children) {
      out.push(...flattenTree(node.children));
    }
  });
  return out;
}

export default function RoomScreen({ roomId, token, user, onLogout }) {
  const [room, setRoom] = useState(null);
  const [files, setFiles] = useState([]);
  const [filesError, setFilesError] = useState('');
  const [currentPath, setCurrentPath] = useState(null);
  const [onlineUsers, setOnlineUsers] = useState([]);
  const [messages, setMessages] = useState([]);
  const [chatInput, setChatInput] = useState('');
  const [output, setOutput] = useState('');
  const [inviteOpen, setInviteOpen] = useState(false);

  const editorRef = useRef(null);
  const monacoRef = useRef(null);
  const chatWsRef = useRef(null);
  const chatEndRef = useRef(null);
  const outputRef = useRef(null);
  const saveTimerRef = useRef(null);
  const remoteCursorIdsRef = useRef([]);
  const remoteCursorStyleRef = useRef(null);

  const isOwner = room?.memberRoles?.[user.email] === 'OWNER';

  // Load room metadata & file tree
  useEffect(() => {
    let active = true;
    setRoom(null);
    setFiles([]);
    setFilesError('');
    setCurrentPath(null);
    setMessages([]);
    setOutput('');

    apiRequest(token, 'GET', '/api/rooms/' + roomId)
      .then((data) => {
        if (!active) return;
        setRoom(data);
        return apiRequest(token, 'GET', `/api/files/rooms/${roomId}/tree`);
      })
      .then((tree) => {
        if (!active || !tree) return;
        const flat = flattenTree(tree.root?.children || []);
        setFiles(flat);
        const firstFile = flat.find((n) => n.type === 'file');
        if (firstFile) setCurrentPath(firstFile.path);
      })
      .catch((e) => {
        if (!active) return;
        alert('Cannot access room: ' + e.message);
        window.location.hash = '#/';
      });

    return () => { active = false; };
  }, [roomId, token]);

  // WebSocket Chat
  useEffect(() => {
    const wsUrl = `ws://localhost:8080/ws/chat/${roomId}?token=${token}`;
    const ws = new WebSocket(wsUrl);
    chatWsRef.current = ws;

    ws.onmessage = (e) => {
      try {
        const msg = JSON.parse(e.data);
        if (msg.op === 'chat.history') {
          setMessages(msg.payload?.messages || []);
        } else if (msg.op === 'chat.message') {
          setMessages((prev) => [...prev, msg.payload]);
        }
      } catch (err) {
        console.error('Chat parse error:', err);
      }
    };
    ws.onerror = (e) => console.error('Chat WS error:', e);
    ws.onclose = () => console.log('Chat WS closed');

    return () => {
      try { ws.close(); } catch (_) {}
      chatWsRef.current = null;
    };
  }, [roomId, token]);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'auto' });
  }, [messages]);

  useEffect(() => {
    if (outputRef.current) {
      outputRef.current.scrollTop = outputRef.current.scrollHeight;
    }
  }, [output]);

  // Yjs + Monaco + Awareness + Remote Cursors
  useEffect(() => {
    const editor = editorRef.current;
    const monaco = monacoRef.current;
    if (!currentPath || !editor || !monaco) return;

    const ydoc = new Y.Doc();
    const ytext = ydoc.getText('content');
    const docName = `${roomId}:${currentPath}`;
    const provider = new WebsocketProvider(
      'ws://localhost:8080/ws/collab',
      docName,
      ydoc,
      { params: { token } }
    );

    provider.awareness.setLocalStateField('user', {
      sub: user.sub,
      email: user.email,
      displayName: user.displayName,
      color: user.color
    });

    let suppressMonaco = false;
    const model = editor.getModel();

    suppressMonaco = true;
    model.setValue('');
    suppressMonaco = false;

    const scheduleSave = () => {
      if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
      saveTimerRef.current = setTimeout(async () => {
        try {
          await apiRequest(
            token,
            'PUT',
            `/api/files/rooms/${roomId}/files/${encodePath(currentPath)}`,
            { content: ytext.toString() }
          );
        } catch (e) {
          console.warn('Save failed:', e.message);
        }
      }, 1000);
    };

    const monacoChangeDisposable = model.onDidChangeContent((e) => {
      if (suppressMonaco || e.isFlush) return;
      ydoc.transact(() => {
        const changes = [...e.changes].sort((a, b) => b.rangeOffset - a.rangeOffset);
        for (const c of changes) {
          if (c.rangeLength > 0) ytext.delete(c.rangeOffset, c.rangeLength);
          if (c.text.length > 0) ytext.insert(c.rangeOffset, c.text);
        }
      });
      scheduleSave();
    });

    const ytextObserver = (event) => {
      if (suppressMonaco) return;
      suppressMonaco = true;
      try {
        let offset = 0;
        for (const d of event.delta) {
          if (d.retain !== undefined) {
            offset += d.retain;
          } else if (d.delete !== undefined) {
            const start = model.getPositionAt(offset);
            const end = model.getPositionAt(offset + d.delete);
            model.applyEdits([{
              range: new monaco.Range(start.lineNumber, start.column, end.lineNumber, end.column),
              text: ''
            }]);
          } else if (d.insert !== undefined) {
            const text = typeof d.insert === 'string' ? d.insert : '';
            const pos = model.getPositionAt(offset);
            model.applyEdits([{
              range: new monaco.Range(pos.lineNumber, pos.column, pos.lineNumber, pos.column),
              text
            }]);
            offset += text.length;
          }
        }
      } finally {
        suppressMonaco = false;
      }
    };
    ytext.observe(ytextObserver);

    const updateAwareness = () => {
      const states = provider.awareness.getStates();
      const users = [];
      states.forEach((state, clientId) => {
        if (state.user) users.push({ clientId, ...state.user });
      });
      setOnlineUsers(users);
    };

    const renderRemoteCursors = () => {
      const states = provider.awareness.getStates();
      const decorations = [];
      const styles = [];

      states.forEach((state, clientId) => {
        if (clientId === provider.awareness.clientID) return;
        if (!state.cursor || !state.user) return;

        const color = state.user.color || '#888';
        let lineNumber = 1;
        let column = 1;
        try {
          const position = model.getPositionAt(state.cursor.anchor);
          lineNumber = position.lineNumber;
          column = position.column;
        } catch (_) {
          return;
        }

        decorations.push({
          range: new monaco.Range(lineNumber, column, lineNumber, column),
          options: {
            className: `remote-cursor remote-cursor-${clientId}`,
            stickiness: monaco.editor.TrackedRangeStickiness.NeverGrowsWhenTypingAtEdges,
            zIndex: 100
          }
        });
        styles.push(`.monaco-editor .remote-cursor-${clientId} { border-left: 2px solid ${color}; }`);
      });

      if (!remoteCursorStyleRef.current) {
        const el = document.createElement('style');
        el.id = 'remote-cursor-styles';
        document.head.appendChild(el);
        remoteCursorStyleRef.current = el;
      }
      remoteCursorStyleRef.current.textContent = styles.join('\n');
      remoteCursorIdsRef.current = editor.deltaDecorations(remoteCursorIdsRef.current, decorations);
    };

    const cursorDisposable = editor.onDidChangeCursorPosition((e) => {
      const offset = model.getOffsetAt(e.position);
      provider.awareness.setLocalStateField('cursor', { anchor: offset, head: offset });
    });

    const initPos = editor.getPosition();
    if (initPos) {
      const offset = model.getOffsetAt(initPos);
      provider.awareness.setLocalStateField('cursor', { anchor: offset, head: offset });
    }

    provider.awareness.on('change', updateAwareness);
    provider.awareness.on('change', renderRemoteCursors);
    updateAwareness();
    renderRemoteCursors();

    provider.on('sync', (isSynced) => {
      if (!isSynced) return;
      setTimeout(async () => {
        if (ytext.length === 0) {
          try {
            const file = await apiRequest(
              token,
              'GET',
              `/api/files/rooms/${roomId}/files/${encodePath(currentPath)}`
            );
            if (ytext.length === 0) {
              ydoc.transact(() => ytext.insert(0, file.content || ''));
            }
          } catch (e) {
            console.warn('No initial content for', currentPath, e.message);
          }
        }
      }, 500);
    });

    return () => {
      if (saveTimerRef.current) clearTimeout(saveTimerRef.current);
      cursorDisposable.dispose();
      monacoChangeDisposable.dispose();
      ytext.unobserve(ytextObserver);
      provider.awareness.off('change', updateAwareness);
      provider.awareness.off('change', renderRemoteCursors);
      provider.disconnect();
      provider.destroy();
      ydoc.destroy();
    };
  }, [roomId, currentPath, token, user]);

  const sendChat = () => {
    const body = chatInput.trim();
    const ws = chatWsRef.current;
    if (!body || !ws || ws.readyState !== 1) return;
    ws.send(JSON.stringify({
      op: 'chat.message',
      roomId,
      ts: Date.now(),
      payload: { body }
    }));
    setChatInput('');
  };

  const runCode = async () => {
    setOutput('Loading Python runtime (first time only, ~10 MB)...\n');
    let py;
    try {
      py = await ensurePyodide();
    } catch (e) {
      setOutput('Failed to load Pyodide: ' + e.message);
      return;
    }

    setOutput('');
    const code = editorRef.current?.getValue() || '';
    py.setStdout({ batched: (s) => setOutput((prev) => prev + s) });
    py.setStderr({ batched: (s) => setOutput((prev) => prev + s) });

    const t0 = performance.now();
    try {
      await py.runPythonAsync(code);
      const ms = Math.round(performance.now() - t0);
      setOutput((prev) => `${prev}\n[exit 0, ${ms}ms]`);
    } catch (e) {
      const ms = Math.round(performance.now() - t0);
      setOutput((prev) => `${prev}\n[exit 1, ${ms}ms] ${(e && e.message) || e}`);
    }
  };

  const copyRoomCode = () => {
    if (room?.roomCode && navigator.clipboard) {
      navigator.clipboard.writeText(room.roomCode).catch(() => {});
    }
  };

  return (
    <div style={{ height: '100vh', display: 'flex', flexDirection: 'column' }}>
      <div className="topbar">
        <div>
          <button onClick={() => { window.location.hash = '#/'; }}>← Rooms</button>
          <span className="room-name" style={{ marginLeft: 12 }}>
            {room?.name || ''}
          </span>
          {room?.roomCode && (
            <span
              className="room-code"
              onClick={copyRoomCode}
              title="Click to copy"
            >
              Code: {room.roomCode}
            </span>
          )}
          {isOwner && (
            <button
              style={{ marginLeft: 8 }}
              onClick={() => setInviteOpen(true)}
            >
              Invite
            </button>
          )}
        </div>
        <div>
          <span className="user-info">{user.email}</span>
          <button onClick={onLogout}>Logout</button>
        </div>
      </div>

      <div className="workspace">
        <div className="sidebar-left">
          <div className="section-header">Files</div>
          <div className="file-tree">
            {filesError && <p className="error-banner">{filesError}</p>}
            {files.map((node) => (
              <div
                key={node.path}
                className={`file-item ${currentPath === node.path ? 'active' : ''}`}
                onClick={() => node.type === 'file' && setCurrentPath(node.path)}
              >
                {node.type === 'file' ? '📄 ' : '📁 '}
                {node.name}
              </div>
            ))}
          </div>

          <div className="section-header">Online</div>
          <div className="aul">
            {onlineUsers.map((u) => {
              const col = u.color || '#888';
              return (
                <span
                  key={u.clientId}
                  className="user-pill"
                  style={{ background: col + '33', color: col }}
                >
                  <span className="dot" style={{ background: col }} />
                  {u.displayName || u.email || '?'}
                </span>
              );
            })}
          </div>
        </div>

        <div className="editor-center">
          <div className="editor-container">
            <Editor
              height="100%"
              defaultLanguage="python"
              theme="vs-dark"
              options={{
                automaticLayout: true,
                fontSize: 14,
                minimap: { enabled: false },
                scrollBeyondLastLine: false
              }}
              onMount={(editor, monaco) => {
                editorRef.current = editor;
                monacoRef.current = monaco;
              }}
            />
          </div>
          <div className="bottom-panel">
            <div className="panel-header">
              <span>Output (Python via Pyodide)</span>
              <button onClick={runCode}>▶ Run</button>
            </div>
            <div ref={outputRef} className="output">{output}</div>
          </div>
        </div>

        <div className="sidebar-right">
          <div className="section-header">Chat</div>
          <div className="chat-messages">
            {messages.map((m, idx) => (
              <div key={idx} className="chat-message">
                <div className="sender">
                  {m.sender?.displayName || m.sender?.email || 'unknown'}
                </div>
                <div className="body">{m.body || ''}</div>
              </div>
            ))}
            <div ref={chatEndRef} />
          </div>
          <div className="chat-input">
            <input
              value={chatInput}
              onChange={(e) => setChatInput(e.target.value)}
              placeholder="Message..."
              onKeyDown={(e) => e.key === 'Enter' && sendChat()}
            />
            <button onClick={sendChat}>Send</button>
          </div>
        </div>
      </div>

      {inviteOpen && (
        <InviteModal
          roomId={roomId}
          token={token}
          onClose={() => setInviteOpen(false)}
        />
      )}
    </div>
  );
}

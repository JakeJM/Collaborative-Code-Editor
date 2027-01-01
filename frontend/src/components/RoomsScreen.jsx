import { useEffect, useState } from 'react';
import { apiRequest } from '../lib/config.js';

export default function RoomsScreen({ token, user, onLogout }) {
  const [rooms, setRooms] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [newRoomName, setNewRoomName] = useState('');
  const [joinCode, setJoinCode] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    apiRequest(token, 'GET', '/api/rooms')
      .then((data) => {
        if (active) setRooms(data || []);
      })
      .catch((e) => {
        if (active) setError(e.message);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => { active = false; };
  }, [token]);

  const createRoom = async () => {
    const name = newRoomName.trim();
    if (!name) return;
    setBusy(true);
    try {
      const room = await apiRequest(token, 'POST', '/api/rooms', { name });
      window.location.hash = '#/room/' + room.id;
    } catch (e) {
      alert('Failed: ' + e.message);
      setBusy(false);
    }
  };

  const joinByCode = async () => {
    const code = joinCode.trim().toUpperCase();
    if (!code) return;
    setBusy(true);
    try {
      const room = await apiRequest(token, 'POST', '/api/rooms/join', { code });
      setJoinCode('');
      window.location.hash = '#/room/' + room.id;
    } catch (e) {
      alert('Join failed: ' + e.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="rooms-screen">
      <div className="topbar">
        <div className="room-name">AC Platform</div>
        <div>
          <span className="user-info">{user.email}</span>
          <button onClick={onLogout}>Logout</button>
        </div>
      </div>

      <div className="rooms-inner">
        <h2>Join a Room</h2>
        <div className="join-row">
          <input
            value={joinCode}
            onChange={(e) => setJoinCode(e.target.value)}
            placeholder="Enter 6-char room code"
            maxLength={6}
            disabled={busy}
            onKeyDown={(e) => e.key === 'Enter' && joinByCode()}
          />
          <button onClick={joinByCode} disabled={busy}>Join</button>
        </div>

        <h2>Your Rooms</h2>
        <div className="new-room">
          <input
            value={newRoomName}
            onChange={(e) => setNewRoomName(e.target.value)}
            placeholder="Room name"
            disabled={busy}
            onKeyDown={(e) => e.key === 'Enter' && createRoom()}
          />
          <button onClick={createRoom} disabled={busy}>+ New Room</button>
        </div>

        <div className="rooms-list">
          {loading && <p className="status">Loading...</p>}
          {error && <p className="error-banner">{error}</p>}
          {!loading && !error && rooms.length === 0 && (
            <p className="status">No rooms yet. Create one above.</p>
          )}
          {!loading && !error && rooms.map((room) => (
            <div
              key={room.id}
              className="room-item"
              onClick={() => { window.location.hash = '#/room/' + room.id; }}
            >
              <div>
                <div className="room-name">{room.name}</div>
                <div className="room-meta">
                  by {room.ownerEmail || room.ownerSub || '?'}
                </div>
              </div>
              <div className="room-meta">
                {new Date(room.createdAt).toLocaleString()}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

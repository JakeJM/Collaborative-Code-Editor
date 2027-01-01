import { useState } from 'react';
import { apiRequest } from '../lib/config.js';

export default function InviteModal({ roomId, token, onClose }) {
  const [email, setEmail] = useState('');
  const [role, setRole] = useState('EDITOR');
  const [result, setResult] = useState(null);

  const submitInvite = async () => {
    const trimmed = email.trim();
    if (!trimmed) return;
    setResult({ type: '', text: 'Sending invite...' });

    try {
      const r = await apiRequest(token, 'POST', `/api/rooms/${roomId}/invites`, {
        email: trimmed,
        role
      });
      setResult({
        type: 'ok',
        text: `Invited ${r.invited} as ${r.role}. They can now see this room in their rooms list.`
      });
      setEmail('');
    } catch (e) {
      setResult({ type: 'err', text: e.message });
    }
  };

  return (
    <div className="modal-backdrop">
      <div className="modal">
        <h3>Invite to room</h3>
        <label htmlFor="invite-email">Email (Gmail)</label>
        <input
          id="invite-email"
          type="email"
          autoFocus
          placeholder="editor@test.local"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
        />

        <label htmlFor="invite-role">Role</label>
        <select
          id="invite-role"
          value={role}
          onChange={(e) => setRole(e.target.value)}
        >
          <option value="EDITOR">EDITOR — can edit and run</option>
          <option value="VIEWER">VIEWER — read-only</option>
        </select>

        {result && (
          <div className={`result ${result.type}`}>{result.text}</div>
        )}

        <div className="actions">
          <button className="secondary" onClick={onClose}>Close</button>
          <button onClick={submitInvite}>Invite</button>
        </div>
      </div>
    </div>
  );
}

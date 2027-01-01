import { useEffect, useRef, useState } from 'react';
import Keycloak from 'keycloak-js';
import { KC_URL, colorFromString } from './lib/config.js';
import RoomsScreen from './components/RoomsScreen.jsx';
import RoomScreen from './components/RoomScreen.jsx';

export default function App() {
  const kcRef = useRef(null);
  const [token, setToken] = useState(null);
  const [user, setUser] = useState(null);
  const [loginError, setLoginError] = useState('');
  const [hash, setHash] = useState(() => window.location.hash || '#/');

  useEffect(() => {
    const onHashChange = () => setHash(window.location.hash || '#/');
    window.addEventListener('hashchange', onHashChange);
    return () => window.removeEventListener('hashchange', onHashChange);
  }, []);

  useEffect(() => {
    const kc = new Keycloak({
      url: KC_URL,
      realm: 'cdac-ide',
      clientId: 'cdac-frontend'
    });
    kcRef.current = kc;
    let refreshTimer;

    kc.init({
      onLoad: 'login-required',
      pkceMethod: 'S256',
      checkLoginIframe: false
    })
      .then((authenticated) => {
        if (!authenticated) {
          setLoginError('Not authenticated');
          return;
        }
        const payload = JSON.parse(atob(kc.token.split('.')[1]));
        setToken(kc.token);
        setUser({
          sub: payload.sub,
          email: payload.email,
          displayName: payload.preferred_username || payload.email,
          color: colorFromString(payload.sub || '')
        });

        refreshTimer = setInterval(() => {
          kc.updateToken(60)
            .then((refreshed) => {
              if (refreshed) setToken(kc.token);
            })
            .catch(() => kc.login());
        }, 30000);
      })
      .catch((e) => {
        setLoginError('Keycloak init failed: ' + (e?.message || e));
      });

    return () => {
      if (refreshTimer) clearInterval(refreshTimer);
    };
  }, []);

  const logout = () => kcRef.current?.logout();

  if (!token || !user) {
    return (
      <div className="app-shell">
        <div className="login-screen">
          <h1>AC Platform Demo</h1>
          <p>Logging in via Keycloak...</p>
          {loginError && <div className="error-banner">{loginError}</div>}
        </div>
      </div>
    );
  }

  const roomId = hash.startsWith('#/room/')
    ? hash.slice('#/room/'.length)
    : null;

  return (
    <div className="app-shell">
      {roomId ? (
        <RoomScreen
          roomId={roomId}
          token={token}
          user={user}
          onLogout={logout}
        />
      ) : (
        <RoomsScreen
          token={token}
          user={user}
          onLogout={logout}
        />
      )}
    </div>
  );
}

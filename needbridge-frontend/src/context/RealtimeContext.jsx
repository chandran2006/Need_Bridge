import { createContext, useContext, useEffect, useRef, useState } from 'react';
import { useAuth } from './AuthContext';
import realtime from '../services/realtime';

const RealtimeContext = createContext({ status: 'disconnected', lastEvent: null, reconnectedAt: 0 });

export const useRealtime = () => useContext(RealtimeContext);

/**
 * Registers a handler for every real-time event. The handler is called for
 * events that match the current user's subscriptions (the backend enforces the
 * real check). The handler is refreshed on every render but subscribed once.
 */
export const useRealtimeEvent = (handler) => {
  const ref = useRef(handler);
  ref.current = handler;

  useEffect(() => {
    return realtime.onEvent((event) => {
      try {
        ref.current(event);
      } catch {
        // ignore handler errors
      }
    });
  }, []);
};

/**
 * Runs the handler once after the socket comes back, so a dashboard can fetch
 * the authoritative REST data it missed while it was offline.
 */
export const useRealtimeReconnect = (handler) => {
  const { reconnectedAt } = useRealtime();
  const ref = useRef(handler);
  ref.current = handler;

  useEffect(() => {
    if (reconnectedAt) ref.current();
  }, [reconnectedAt]);
};

/**
 * Connects the socket after login and disconnects on logout.
 * Subscribes to the topics the backend allows for this user's role.
 */
export const RealtimeProvider = ({ children }) => {
  const { user } = useAuth();
  const [status, setStatus] = useState(realtime.getStatus());
  const [lastEvent, setLastEvent] = useState(null);
  const [reconnectedAt, setReconnectedAt] = useState(0);
  const wasOffline = useRef(false);

  useEffect(() => {
    return realtime.onStatus((next) => {
      setStatus(next);
      if (next === 'reconnecting' || next === 'disconnected' || next === 'error') {
        wasOffline.current = true;
      }
      if (next === 'connected' && wasOffline.current) {
        wasOffline.current = false;
        setReconnectedAt(Date.now());
      }
    });
  }, []);

  useEffect(() => {
    return realtime.onEvent((event) => setLastEvent(event));
  }, []);

  useEffect(() => {
    if (user && user.username) {
      const token = localStorage.getItem('token');
      realtime.connect(token);
      realtime.subscribe('/topic/public/updates');
      realtime.subscribe(`/topic/user/${user.username}`);
      if (user.role) realtime.subscribe(`/topic/role/${user.role}`);
      if (user.role === 'ADMIN') realtime.subscribe('/topic/admin/events');
    } else {
      realtime.disconnect();
    }
  }, [user]);

  return (
    <RealtimeContext.Provider value={{ status, lastEvent, reconnectedAt }}>
      {children}
    </RealtimeContext.Provider>
  );
};

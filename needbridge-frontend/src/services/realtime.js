import { Client } from '@stomp/stompjs';
import SockJS from 'sockjs-client';

const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080';
const WS_URL = import.meta.env.VITE_WS_URL || `${API_BASE}/ws`;

const MAX_SEEN = 500;
const MAX_DELAY = 30000;

/**
 * One STOMP client for the whole app.
 *
 * - authenticates with the JWT on CONNECT
 * - subscribes only to the destinations the user is allowed to read
 *   (the backend checks this again in WebSocketAuthHandler)
 * - reconnects with exponential backoff and restores subscriptions
 * - drops duplicate events by eventId
 * - never throws to the caller
 */
class RealtimeClient {
  constructor() {
    this.client = null;
    this.status = 'disconnected';
    this.eventHandlers = new Set();
    this.statusHandlers = new Set();
    this.desired = new Set();
    this.active = new Map();
    this.seen = new Set();
    this.seenOrder = [];
    this.attempt = 0;
    this.manualClose = false;
    this.currentToken = null;
  }

  getStatus() {
    return this.status;
  }

  setStatus(next) {
    if (this.status === next) return;
    this.status = next;
    this.statusHandlers.forEach((handler) => {
      try {
        handler(next);
      } catch {
        // a bad listener must not break the socket
      }
    });
  }

  onStatus(handler) {
    this.statusHandlers.add(handler);
    return () => this.statusHandlers.delete(handler);
  }

  onEvent(handler) {
    this.eventHandlers.add(handler);
    return () => this.eventHandlers.delete(handler);
  }

  connect(token) {
    if (!token) return;
    if (this.client && this.client.active && this.currentToken === token) return;
    if (this.client) this.disconnect();

    this.currentToken = token;
    this.manualClose = false;
    this.attempt = 0;
    this.setStatus('connecting');

    const client = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 0,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      debug: () => {},
      onConnect: () => {
        this.attempt = 0;
        this.setStatus('connected');
        this.resubscribeAll();
      },
      onWebSocketClose: () => {
        this.active.clear();
        if (this.manualClose) {
          this.setStatus('disconnected');
          return;
        }
        const delay = Math.min(MAX_DELAY, 1000 * 2 ** this.attempt);
        this.attempt = Math.min(this.attempt + 1, 6);
        if (this.client) this.client.reconnectDelay = delay;
        this.setStatus('reconnecting');
      },
      onStompError: () => {
        this.setStatus('error');
      },
    });

    this.client = client;
    client.activate();
  }

  disconnect() {
    this.manualClose = true;
    this.active.clear();
    this.desired.clear();
    this.currentToken = null;
    if (this.client) {
      try {
        this.client.deactivate();
      } catch {
        // ignore
      }
      this.client = null;
    }
    this.setStatus('disconnected');
  }

  subscribe(destination) {
    if (!destination) return;
    this.desired.add(destination);
    if (this.client && this.client.connected) this.subscribeOne(destination);
  }

  unsubscribe(destination) {
    this.desired.delete(destination);
    const sub = this.active.get(destination);
    if (sub) {
      try {
        sub.unsubscribe();
      } catch {
        // ignore
      }
      this.active.delete(destination);
    }
  }

  subscribeOne(destination) {
    if (this.active.has(destination)) return;
    try {
      const sub = this.client.subscribe(destination, (message) =>
        this.handleMessage(destination, message)
      );
      this.active.set(destination, sub);
    } catch {
      // The broker may not be ready yet; the next connect restores it.
    }
  }

  resubscribeAll() {
    this.active.clear();
    this.desired.forEach((destination) => this.subscribeOne(destination));
  }

  handleMessage(destination, message) {
    let event;
    try {
      event = JSON.parse(message.body);
    } catch {
      return;
    }
    if (!event || typeof event !== 'object' || !event.eventType) return;
    if (event.eventId) {
      if (this.seen.has(event.eventId)) return;
      this.seen.add(event.eventId);
      this.seenOrder.push(event.eventId);
      if (this.seenOrder.length > MAX_SEEN) {
        this.seen.delete(this.seenOrder.shift());
      }
    }
    const safeEvent = {
      eventId: event.eventId || null,
      eventType: event.eventType,
      entityType: event.entityType || null,
      entityId: event.entityId || null,
      status: event.status || null,
      version: typeof event.version === 'number' ? event.version : null,
      audience: event.audience || null,
      timestamp: event.timestamp || null,
      data: event.data && typeof event.data === 'object' ? event.data : {},
      destination,
    };
    this.eventHandlers.forEach((handler) => {
      try {
        handler(safeEvent);
      } catch {
        // a bad listener must not break the socket
      }
    });
  }
}

export const realtime = new RealtimeClient();
export default realtime;

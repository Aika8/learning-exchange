import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { WS_URL } from '../config';
import { MarketSocket } from './socket';

/** Stand-in for the browser WebSocket: records what is sent and lets the test fire the events. */
class FakeWebSocket {
  static readonly CONNECTING = 0;
  static readonly OPEN = 1;
  static readonly CLOSED = 3;
  static made: FakeWebSocket[] = [];

  readyState = FakeWebSocket.CONNECTING;
  sent: unknown[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((e: { data: string }) => void) | null = null;
  onclose: (() => void) | null = null;

  constructor(readonly url: string) {
    FakeWebSocket.made.push(this);
  }

  send(text: string) {
    this.sent.push(JSON.parse(text));
  }

  close() {
    this.readyState = FakeWebSocket.CLOSED;
    this.onclose?.();
  }

  /** Test helpers. */
  fireOpen() {
    this.readyState = FakeWebSocket.OPEN;
    this.onopen?.();
  }

  fireMessage(data: string) {
    this.onmessage?.({ data });
  }

  /** The server or the network drops the connection. */
  drop() {
    this.readyState = FakeWebSocket.CLOSED;
    this.onclose?.();
  }
}

function last(): FakeWebSocket {
  const ws = FakeWebSocket.made[FakeWebSocket.made.length - 1];
  if (!ws) throw new Error('no socket was opened');
  return ws;
}

function openSocket(token: string | null = null) {
  const socket = new MarketSocket(token);
  const ws = last();
  ws.fireOpen();
  return { socket, ws };
}

describe('MarketSocket', () => {
  beforeEach(() => {
    FakeWebSocket.made = [];
    vi.stubGlobal('WebSocket', FakeWebSocket);
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('sends one subscribe for the first handler of a channel and none for the second', () => {
    const { socket, ws } = openSocket();
    socket.subscribe('clock', () => {});
    socket.subscribe('clock', () => {});
    expect(ws.sent).toEqual([{ op: 'subscribe', channel: 'clock' }]);
  });

  it('sends unsubscribe only when the last handler of a channel leaves', () => {
    const { socket, ws } = openSocket();
    const off1 = socket.subscribe('clock', () => {});
    const off2 = socket.subscribe('clock', () => {});
    off1();
    expect(ws.sent).toEqual([{ op: 'subscribe', channel: 'clock' }]);
    off2();
    expect(ws.sent).toEqual([
      { op: 'subscribe', channel: 'clock' },
      { op: 'unsubscribe', channel: 'clock' },
    ]);
  });

  it('subscribes on open to channels taken while the socket was still connecting', () => {
    const socket = new MarketSocket(null);
    const ws = last();
    socket.subscribe('clock', () => {});
    expect(ws.sent).toEqual([]);
    ws.fireOpen();
    expect(ws.sent).toEqual([{ op: 'subscribe', channel: 'clock' }]);
  });

  it('opens a new socket 1 s after a drop and re-subscribes every channel', () => {
    const { socket, ws } = openSocket();
    socket.subscribe('clock', () => {});
    socket.subscribe('market.SILK-SPARK.book', () => {});
    ws.drop();

    vi.advanceTimersByTime(999);
    expect(FakeWebSocket.made).toHaveLength(1);
    vi.advanceTimersByTime(1);
    expect(FakeWebSocket.made).toHaveLength(2);

    const ws2 = last();
    ws2.fireOpen();
    expect(ws2.sent).toEqual([
      { op: 'subscribe', channel: 'clock' },
      { op: 'subscribe', channel: 'market.SILK-SPARK.book' },
    ]);
  });

  it('delivers messages to handlers of the new socket after a reconnect', () => {
    const { socket, ws } = openSocket();
    const got: unknown[] = [];
    socket.subscribe('clock', (d) => got.push(d));
    ws.drop();
    vi.advanceTimersByTime(1000);
    const ws2 = last();
    ws2.fireOpen();
    ws2.fireMessage(JSON.stringify({ channel: 'clock', data: { tick: 7 } }));
    expect(got).toEqual([{ tick: 7 }]);
  });

  it('does not reconnect after close()', () => {
    const { socket } = openSocket();
    socket.subscribe('clock', () => {});
    socket.close();
    vi.advanceTimersByTime(10_000);
    expect(FakeWebSocket.made).toHaveLength(1);
  });

  it('calls every handler of the message channel with its data, and only those', () => {
    const { socket, ws } = openSocket();
    const clock: unknown[] = [];
    const book: unknown[] = [];
    socket.subscribe('clock', (d) => clock.push(['a', d]));
    socket.subscribe('clock', (d) => clock.push(['b', d]));
    socket.subscribe('market.SILK-SPARK.book', (d) => book.push(d));
    ws.fireMessage(JSON.stringify({ channel: 'clock', data: 1 }));
    expect(clock).toEqual([
      ['a', 1],
      ['b', 1],
    ]);
    expect(book).toEqual([]);
  });

  it('calls no handler for a message that carries only an error', () => {
    const { socket, ws } = openSocket();
    const handler = vi.fn();
    socket.subscribe('clock', handler);
    ws.fireMessage(JSON.stringify({ channel: 'clock', error: 'forbidden' }));
    expect(handler).not.toHaveBeenCalled();
  });

  it('does not throw out of onmessage on invalid JSON and keeps working', () => {
    const { socket, ws } = openSocket();
    const handler = vi.fn();
    socket.subscribe('clock', handler);
    expect(() => ws.fireMessage('not json{')).not.toThrow();
    ws.fireMessage(JSON.stringify({ channel: 'clock', data: 2 }));
    expect(handler).toHaveBeenCalledWith(2);
  });

  it('puts the token into the URL encoded', () => {
    new MarketSocket('a b&c=d/é');
    expect(last().url).toBe(`${WS_URL}?token=a%20b%26c%3Dd%2F%C3%A9`);
  });

  it('opens the bare URL without a token', () => {
    new MarketSocket(null);
    expect(last().url).toBe(WS_URL);
  });
});

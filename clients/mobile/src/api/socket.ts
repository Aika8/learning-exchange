import { WS_URL } from '../config';
import { Channels } from './channels';
import type { Schemas } from './client';

type Handler = (data: unknown) => void;

/**
 * One WebSocket for all channels of api/asyncapi.yaml. Re-subscribes after a reconnect.
 * The handler bookkeeping (Observer) lives in ./channels.ts; this class only talks to the socket.
 */
export class MarketSocket {
  private ws: WebSocket | null = null;
  private channels = new Channels();
  private closed = false;

  constructor(private readonly token: string | null) {
    this.open();
  }

  subscribe(channel: string, handler: Handler): () => void {
    const sub = this.channels.add(channel, handler);
    if (sub.first) this.send({ op: 'subscribe', channel });
    return () => {
      if (sub.remove().last) this.send({ op: 'unsubscribe', channel });
    };
  }

  close() {
    this.closed = true;
    this.ws?.close();
  }

  private open() {
    const url = this.token ? `${WS_URL}?token=${encodeURIComponent(this.token)}` : WS_URL;
    const ws = new WebSocket(url);
    this.ws = ws;
    ws.onopen = () => this.channels.channels().forEach((channel) => this.send({ op: 'subscribe', channel }));
    ws.onmessage = (e) => this.channels.dispatch(String(e.data));
    ws.onclose = () => {
      if (!this.closed) setTimeout(() => this.open(), 1000);
    };
  }

  private send(msg: Schemas['WsClientMessage']) {
    if (this.ws?.readyState === WebSocket.OPEN) this.ws.send(JSON.stringify(msg));
  }
}

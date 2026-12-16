type Handler = (data: unknown) => void;

/**
 * Pattern: Observer — components subscribe to api/asyncapi.yaml channels and get callbacks; kept free of Expo and
 * WebSocket so it can be tested. See docs/adr/0003-contract-first-api.md
 *
 * `add` says whether this is the channel's first handler (send subscribe); `remove` says whether it was the last
 * (send unsubscribe). `dispatch` hands a raw server message to the handlers of its channel.
 */
export class Channels {
  private handlers: Map<string, Set<Handler>> = new Map();

  add(channel: string, handler: Handler): { first: boolean; remove(): { last: boolean } } {
    let set = this.handlers.get(channel);
    const first = set === undefined;
    if (!set) {
      set = new Set();
      this.handlers.set(channel, set);
    }
    const own = set;
    own.add(handler);
    let removed = false;
    return {
      first,
      remove: () => {
        if (removed) return { last: false };
        removed = true;
        own.delete(handler);
        if (own.size === 0 && this.handlers.get(channel) === own) {
          this.handlers.delete(channel);
          return { last: true };
        }
        return { last: false };
      },
    };
  }

  /** Channels that have at least one handler: what to subscribe to again after a reconnect. */
  channels(): string[] {
    return [...this.handlers.keys()];
  }

  /** Parses one server message; calls the channel's handlers when it carries `data`. Invalid JSON is ignored. */
  dispatch(rawMessage: string): void {
    let msg: unknown;
    try {
      msg = JSON.parse(rawMessage);
    } catch {
      return;
    }
    if (typeof msg !== 'object' || msg === null) return;
    const { channel, data } = msg as { channel?: unknown; data?: unknown };
    if (typeof channel !== 'string' || data === undefined) return;
    const set = this.handlers.get(channel);
    if (!set) return;
    [...set].forEach((h) => h(data));
  }
}

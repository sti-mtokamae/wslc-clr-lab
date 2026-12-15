// The host supplies its React instance. No application imports or bundled React.
export function createReactBridge({ React, jsxRuntime, scheduler, createRoot }) {
  if (!React?.useSyncExternalStore) throw new Error('React 18 or newer is required');
  const entries = new Map(), roots = new Map(), slots = new Map(), listeners = new Set();
  const watchers = new Set();
  let generation = 0, lastError = null, disposed = false;
  const alive = () => { if (disposed) throw new Error('React bridge is disposed'); };
  const notify = () => { for (const listener of listeners) listener(); };
  const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener); };

  class Boundary extends React.Component {
    state = { failed: false };
    static getDerivedStateFromError() { return { failed: true }; }
    componentDidCatch(error) { lastError = String(error); }
    render() { return this.state.failed ? null : this.props.children; }
  }

  function Slot({ name = 'main' }) {
    const entry = React.useSyncExternalStore(subscribe, () => entries.get(name) ?? null);
    React.useEffect(() => {
      slots.set(name, (slots.get(name) ?? 0) + 1);
      return () => {
        const count = slots.get(name) - 1;
        if (count) slots.set(name, count); else slots.delete(name);
      };
    }, [name]);
    return entry ? React.createElement(Boundary, { key: entry.generation },
      React.createElement(entry.component, entry.props)) : null;
  }

  function detachRoot(container) {
    const root = roots.get(container);
    if (!root) return;
    roots.delete(container);
    root.unmount();
  }

  function attachRoot(container, { slot = 'main' } = {}) {
    alive();
    if (!container?.isConnected) throw new Error('Expected a connected island element');
    if (!createRoot) throw new Error('The host must supply createRoot for independent islands');
    if (roots.has(container)) throw new Error('This bridge already owns the island root');
    const root = createRoot(container);
    roots.set(container, root);
    root.render(React.createElement(Slot, { name: slot }));
  }

  // Removal releases React effects; reinsertion creates a fresh root. Only
  // containers matching this host-selected selector are owned by the watcher.
  function watchRoots(selector, { slot = 'main' } = {}) {
    alive();
    const owned = new Set();
    const scan = () => {
      for (const node of owned) {
        if (!node.isConnected || !node.matches(selector)) { detachRoot(node); owned.delete(node); }
      }
      for (const node of document.querySelectorAll(selector)) {
        if (!owned.has(node) && !roots.has(node)) { attachRoot(node, { slot }); owned.add(node); }
      }
    };
    const observer = new MutationObserver(scan);
    observer.observe(document.documentElement, { childList: true, subtree: true });
    scan();
    const stop = () => {
      observer.disconnect();
      for (const node of owned) detachRoot(node);
      owned.clear(); watchers.delete(stop);
    };
    watchers.add(stop);
    return stop;
  }

  return {
    React, jsxRuntime, scheduler, Slot, attachRoot, detachRoot, watchRoots,
    mount(component, { slot = 'main', props = {} } = {}) {
      alive();
      if (typeof component !== 'function') throw new TypeError('Expected a React component function');
      lastError = null;
      entries.set(slot, { component, props, generation: ++generation });
      notify();
      return generation;
    },
    unmount(slot = 'main') { alive(); entries.delete(slot); notify(); },
    status: () => ({ reactVersion: React.version, generation, lastError,
      mountedSlots: Object.fromEntries(slots), roots: roots.size,
      entries: [...entries.keys()], disposed }),
    dispose() {
      if (disposed) return;
      for (const stop of [...watchers]) stop();
      for (const node of [...roots.keys()]) detachRoot(node);
      entries.clear(); notify(); disposed = true;
    }
  };
}

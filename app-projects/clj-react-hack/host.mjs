import { React, createRoot, createStandaloneBridge } from '../../browser-repl/extensions/react/standalone.mjs';
const bridge = createStandaloneBridge();
const Context = React.createContext('outside-provider');
window.__browserReplReact = bridge;
window.__reactLabHost = { Context, setValue: null };
function Host() {
  const [value, setValue] = React.useState('host-provider');
  window.__reactLabHost.setValue = setValue;
  return React.createElement(Context.Provider, { value },
    React.createElement('section', null,
      React.createElement('p', { id: 'host-context' }, value),
      React.createElement(bridge.Slot)));
}
createRoot(document.getElementById('host-root')).render(React.createElement(Host));
bridge.watchRoots('#isolated-island', { slot: 'isolated' });

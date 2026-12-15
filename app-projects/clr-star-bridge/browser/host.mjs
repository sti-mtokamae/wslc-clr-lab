import { createStandaloneBridge } from '../../../browser-repl/extensions/react/standalone.mjs';
const bridge = createStandaloneBridge();
window.__browserReplReact = bridge;
bridge.watchRoots('#react-root');

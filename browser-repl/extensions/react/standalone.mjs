// For pages without an existing React runtime. Existing React applications
// instead import bridge.mjs and supply their own React/renderer instances.
import * as React from 'react';
import * as jsxRuntime from 'react/jsx-runtime';
import * as scheduler from 'scheduler';
import { createRoot } from 'react-dom/client';
import { createReactBridge } from './bridge.mjs';
export { React, createRoot };
export const createStandaloneBridge = () => createReactBridge({ React, jsxRuntime, scheduler, createRoot });

import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.jsx';
import { applyTheme, initialTheme } from './theme.js';
import './styles.css';

// Apply a known theme before the first render to avoid a flash.
applyTheme(initialTheme() || 'light');

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
);

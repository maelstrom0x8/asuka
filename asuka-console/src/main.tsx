import { StrictMode, type ReactNode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MotionConfig } from 'motion/react';
import './index.css';
import './styles/workbench.css';
import App from './App';
import { PreferencesProvider, usePreferences } from './preferences';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      retry: 1,
    },
  },
});

function MotionGate({ children }: { children: ReactNode }) {
  const { preferences } = usePreferences();
  return (
    <MotionConfig reducedMotion={preferences.reduceMotion ? 'always' : 'user'}>
      {children}
    </MotionConfig>
  );
}

const rootElement = document.getElementById('root');
if (!rootElement) {
  throw new Error('Root element #root not found in document.');
}

createRoot(rootElement).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <PreferencesProvider>
        <MotionGate>
          <BrowserRouter>
            <App />
          </BrowserRouter>
        </MotionGate>
      </PreferencesProvider>
    </QueryClientProvider>
  </StrictMode>,
);

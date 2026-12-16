import React from 'react';

export default class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { hasError: false, error: null };
  }

  static getDerivedStateFromError(error) {
    return { hasError: true, error };
  }

  render() {
    if (this.state.hasError) {
      return (
        <div className="min-h-screen bg-[#F6F8FA] dark:bg-[#090D16] flex items-center justify-center p-6">
          <div className="max-w-md w-full erp-card p-6 space-y-4">
            <h1 className="text-lg font-bold text-slate-900 dark:text-white">Unexpected Interface Error</h1>
            <p className="text-sm text-slate-600 dark:text-slate-300">
              {this.state.error?.message || 'An unexpected rendering error occurred.'}
            </p>
            <button
              type="button"
              onClick={() => {
                this.setState({ hasError: false, error: null });
                window.location.assign('/');
              }}
              className="erp-btn-primary text-sm"
            >
              Reload Workspace
            </button>
          </div>
        </div>
      );
    }
    return this.props.children;
  }
}

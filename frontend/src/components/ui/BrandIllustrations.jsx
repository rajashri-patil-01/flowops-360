import React from 'react';

export function OrderToCashFlowSvg() {
  return (
    <svg
      viewBox="0 0 560 210"
      className="w-full h-auto select-none"
      fill="none"
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="nodeGlow" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#635BFF" stopOpacity="0.32" />
          <stop offset="100%" stopColor="#4F46E5" stopOpacity="0.06" />
        </linearGradient>
      </defs>

      {/* Connector Rails */}
      <line x1="112" y1="88" x2="178" y2="88" stroke="#262B3D" strokeWidth="1.5" />
      <line x1="258" y1="88" x2="324" y2="88" stroke="#262B3D" strokeWidth="1.5" />
      <line x1="404" y1="88" x2="470" y2="88" stroke="#262B3D" strokeWidth="1.5" />

      {/* Animated Data Packets */}
      <line x1="112" y1="88" x2="178" y2="88" stroke="#635BFF" strokeWidth="2" className="animate-flow-dash" />
      <line x1="258" y1="88" x2="324" y2="88" stroke="#10B981" strokeWidth="2" className="animate-flow-dash" />
      <line x1="404" y1="88" x2="470" y2="88" stroke="#818CF8" strokeWidth="2" className="animate-flow-dash" />

      {/* Stage 1: Order */}
      <g>
        <rect x="24" y="42" width="90" height="92" rx="14" fill="#10121A" stroke="#262B3D" strokeWidth="1.5" />
        <rect x="34" y="54" width="28" height="28" rx="8" fill="url(#nodeGlow)" stroke="#635BFF" strokeOpacity="0.45" />
        <path d="M43 68h10M43 73h6" stroke="#A5B4FC" strokeWidth="2" strokeLinecap="round" />
        <text x="34" y="102" fill="#F8FAFC" fontSize="11.5" fontWeight="600">1. Order</text>
        <text x="34" y="118" fill="#64748B" fontSize="9.5">Draft &amp; tax</text>
      </g>

      {/* Stage 2: Stock Lock */}
      <g>
        <rect x="174" y="42" width="90" height="92" rx="14" fill="#10121A" stroke="#262B3D" strokeWidth="1.5" />
        <rect x="184" y="54" width="28" height="28" rx="8" fill="url(#nodeGlow)" stroke="#635BFF" strokeOpacity="0.45" />
        <rect x="193" y="66" width="10" height="8" rx="2" stroke="#A5B4FC" strokeWidth="1.7" />
        <path d="M195 66v-2.5a3 3 0 0 1 6 0V66" stroke="#A5B4FC" strokeWidth="1.7" />
        <text x="184" y="102" fill="#F8FAFC" fontSize="11.5" fontWeight="600">2. Reserve</text>
        <text x="184" y="118" fill="#64748B" fontSize="9.5">Row lock</text>
      </g>

      {/* Stage 3: Settle & Invoice */}
      <g>
        <rect x="320" y="42" width="90" height="92" rx="14" fill="#10121A" stroke="#262B3D" strokeWidth="1.5" />
        <rect x="330" y="54" width="28" height="28" rx="8" fill="#064E3B" fillOpacity="0.45" stroke="#10B981" strokeOpacity="0.45" />
        <path d="M339 68l3.5 3.5L349 64" stroke="#34D399" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
        <text x="330" y="102" fill="#F8FAFC" fontSize="11.5" fontWeight="600">3. Settle</text>
        <text x="330" y="118" fill="#64748B" fontSize="9.5">Pay &amp; PDF</text>
      </g>

      {/* Stage 4: Fulfill */}
      <g>
        <rect x="466" y="42" width="76" height="92" rx="14" fill="#10121A" stroke="#262B3D" strokeWidth="1.5" />
        <rect x="476" y="54" width="28" height="28" rx="8" fill="url(#nodeGlow)" stroke="#635BFF" strokeOpacity="0.45" />
        <path d="M484 71h12M492 66l5 5-5 5" stroke="#C7D2FE" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
        <text x="476" y="102" fill="#F8FAFC" fontSize="11.5" fontWeight="600">4. Ship</text>
        <text x="476" y="118" fill="#64748B" fontSize="9.5">Fulfilled</text>
      </g>

      {/* Subtle status baseline */}
      <rect x="24" y="156" width="518" height="32" rx="8" fill="#090A0F" stroke="#262B3D" />
      <circle cx="42" cy="172" r="4" fill="#10B981" className="animate-pulse" />
      <text x="54" y="176" fill="#CBD5E1" fontSize="10.5" fontWeight="500">
        Mumbai Hub (WH-MUM) • Stock locked • GST Invoice #INV-2026-0042 issued
      </text>
    </svg>
  );
}

export function EmptyBoxSvg() {
  return (
    <svg viewBox="0 0 120 96" className="w-24 h-20 text-slate-300 dark:text-slate-700 animate-float-slow" fill="none" aria-hidden="true">
      <rect x="22" y="28" width="76" height="50" rx="10" fill="currentColor" fillOpacity="0.22" stroke="currentColor" strokeWidth="1.5" />
      <path d="M22 44h76" stroke="currentColor" strokeWidth="1.5" />
      <path d="M46 28l8-12h12l8 12" stroke="#635BFF" strokeOpacity="0.7" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" />
      <rect x="48" y="53" width="24" height="6" rx="3" fill="#635BFF" fillOpacity="0.5" />
      <circle cx="96" cy="20" r="3" fill="#635BFF" fillOpacity="0.65" />
      <circle cx="16" cy="64" r="2.5" fill="#10B981" fillOpacity="0.65" />
    </svg>
  );
}

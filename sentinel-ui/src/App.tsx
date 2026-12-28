import { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clock,
  Lock,
  RefreshCw,
  ShieldAlert,
  XCircle,
} from 'lucide-react';
import { approveIncident, dismissIncident, fetchIncidents } from './api/sentinelApi';
import type { Incident, IncidentStatus, Severity } from './types/incident';

const SEVERITY_BORDER: Record<Severity, string> = {
  CRITICAL: 'border-l-red-500',
  HIGH: 'border-l-orange-500',
  MEDIUM: 'border-l-amber-500',
  LOW: 'border-l-sky-500',
};

const SEVERITY_BADGE: Record<Severity, string> = {
  CRITICAL: 'bg-red-500/20 text-red-300',
  HIGH: 'bg-orange-500/20 text-orange-300',
  MEDIUM: 'bg-amber-500/20 text-amber-300',
  LOW: 'bg-sky-500/20 text-sky-300',
};

const STATUS_BADGE: Record<IncidentStatus, string> = {
  AWAITING_APPROVAL: 'bg-amber-500/20 text-amber-200',
  RESOLVED: 'bg-emerald-500/20 text-emerald-300',
  DISMISSED: 'bg-slate-500/20 text-slate-300',
  INVESTIGATING: 'bg-sky-500/20 text-sky-200',
  OPEN: 'bg-sky-500/20 text-sky-200',
};

export default function App() {
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [expandedId, setExpandedId] = useState<number | null>(null);
  const [actionLoadingId, setActionLoadingId] = useState<number | null>(null);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);

  const loadData = useCallback(async () => {
    try {
      const data = await fetchIncidents();
      setIncidents([...data].sort((a, b) => b.id - a.id));
      setError(null);
      setLastUpdated(new Date());
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to reach sentinel-core');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
    const interval = setInterval(loadData, 5000);
    return () => clearInterval(interval);
  }, [loadData]);

  const handleApprove = async (id: number) => {
    setActionLoadingId(id);
    try {
      const updated = await approveIncident(id);
      setIncidents((prev) => prev.map((inc) => (inc.id === id ? updated : inc)));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Approval failed');
    } finally {
      setActionLoadingId(null);
    }
  };

  const handleDismiss = async (id: number) => {
    setActionLoadingId(id);
    try {
      const updated = await dismissIncident(id);
      setIncidents((prev) => prev.map((inc) => (inc.id === id ? updated : inc)));
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Dismiss failed');
    } finally {
      setActionLoadingId(null);
    }
  };

  const awaitingCount = incidents.filter((i) => i.status === 'AWAITING_APPROVAL').length;
  const resolvedCount = incidents.filter((i) => i.status === 'RESOLVED').length;
  const investigatingCount = incidents.filter(
    (i) => i.status === 'OPEN' || i.status === 'INVESTIGATING'
  ).length;

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <div className="mx-auto max-w-6xl px-6 py-7 pb-16">
        {/* Topbar */}
        <header className="mb-6 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <ShieldAlert size={28} className="text-sky-400" />
            <div>
              <h1 className="text-2xl font-bold tracking-tight">Sentinel War-Room</h1>
              <p className="text-sm text-slate-400">
                Autonomous Telemetry, AI Root-Cause &amp; HMAC Enforcement
              </p>
            </div>
          </div>

          <div className="flex items-center gap-3">
            {lastUpdated && (
              <span className="text-xs text-slate-400">
                Updated {lastUpdated.toLocaleTimeString()}
              </span>
            )}
            <button
              onClick={loadData}
              className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-800 px-3.5 py-2 text-sm font-medium text-slate-100 transition hover:bg-slate-700"
            >
              <RefreshCw size={15} />
              Refresh
            </button>
          </div>
        </header>

        {/* Stats */}
        <section className="mb-6 grid grid-cols-2 gap-3.5 sm:grid-cols-4">
          <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
            <span className="mb-1 block text-xs text-slate-400">Total Incidents</span>
            <strong className="text-2xl font-bold">{incidents.length}</strong>
          </div>
          <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
            <span className="mb-1 block text-xs text-slate-400">Awaiting Approval</span>
            <strong className="text-2xl font-bold text-amber-400">{awaitingCount}</strong>
          </div>
          <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
            <span className="mb-1 block text-xs text-slate-400">Investigating</span>
            <strong className="text-2xl font-bold text-sky-400">{investigatingCount}</strong>
          </div>
          <div className="rounded-xl border border-slate-800 bg-slate-900 p-4">
            <span className="mb-1 block text-xs text-slate-400">Resolved &amp; Enforced</span>
            <strong className="text-2xl font-bold text-emerald-400">{resolvedCount}</strong>
          </div>
        </section>

        {/* Error Banner */}
        {error && (
          <div className="mb-5 rounded-lg border border-red-500/50 bg-red-500/15 px-4 py-3 text-sm text-red-200">
            {error}
          </div>
        )}

        {/* Incident List */}
        <main className="flex flex-col gap-3">
          {loading ? (
            <div className="rounded-xl border border-dashed border-slate-700 bg-slate-900 py-12 text-center text-sm text-slate-400">
              Loading incidents from sentinel-core...
            </div>
          ) : incidents.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-700 bg-slate-900 py-12 text-center text-sm text-slate-400">
              No incidents detected yet.
            </div>
          ) : (
            incidents.map((inc) => {
              const isExpanded = expandedId === inc.id;
              const canAct = inc.status !== 'RESOLVED' && inc.status !== 'DISMISSED';

              return (
                <article
                  key={inc.id}
                  className={`overflow-hidden rounded-xl border border-slate-800 border-l-4 bg-slate-900 ${SEVERITY_BORDER[inc.severity]}`}
                >
                  {/* Card Header */}
                  <div
                    onClick={() => setExpandedId(isExpanded ? null : inc.id)}
                    className="flex cursor-pointer items-center justify-between px-5 py-4 transition hover:bg-slate-800/40"
                  >
                    <div>
                      <div className="mb-2 flex flex-wrap items-center gap-2">
                        <span className="font-mono text-xs text-slate-400">#{inc.id}</span>
                        <span
                          className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold tracking-wide ${SEVERITY_BADGE[inc.severity]}`}
                        >
                          {inc.severity}
                        </span>
                        <span
                          className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold tracking-wide ${STATUS_BADGE[inc.status]}`}
                        >
                          {inc.status}
                        </span>
                        <span className="rounded-full bg-slate-800 px-2.5 py-0.5 text-xs text-slate-300">
                          {inc.appName}
                        </span>
                      </div>

                      <h2 className="mb-2 text-base font-semibold">{inc.triggerRule}</h2>

                      <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-400">
                        <span>
                          Target:{' '}
                          <code className="rounded bg-slate-800 px-1.5 py-0.5 text-slate-200">
                            {inc.targetIdentifier}
                          </code>
                        </span>
                        {inc.recommendedAction && (
                          <span>
                            Action:{' '}
                            <strong className="text-slate-200">{inc.recommendedAction}</strong>
                          </span>
                        )}
                        {inc.confidenceScore !== null && (
                          <span>Confidence: {inc.confidenceScore}%</span>
                        )}
                        <span className="inline-flex items-center gap-1">
                          <Clock size={12} />
                          {new Date(inc.createdAt).toLocaleString()}
                        </span>
                      </div>
                    </div>

                    <div className="text-slate-400">
                      {isExpanded ? <ChevronUp size={20} /> : <ChevronDown size={20} />}
                    </div>
                  </div>

                  {/* Expanded Body */}
                  {isExpanded && (
                    <div className="flex flex-col gap-4 border-t border-slate-800 px-5 py-4">
                      {inc.aiSummary ? (
                        <div className="rounded-lg border border-sky-500/25 bg-sky-500/5 p-4">
                          <div className="mb-2.5 flex items-center gap-2 text-sky-400">
                            <Activity size={16} />
                            <strong className="text-sm">AI Root-Cause Analysis</strong>
                            {inc.aiSummary.rootCauseLayer && (
                              <span className="ml-auto rounded-full bg-slate-800 px-2.5 py-0.5 text-xs text-slate-200">
                                Layer: {inc.aiSummary.rootCauseLayer}
                              </span>
                            )}
                          </div>

                          {inc.aiSummary.hypothesis && (
                            <p className="mb-3 text-sm leading-relaxed text-slate-200">
                              <strong className="text-slate-100">Hypothesis:</strong>{' '}
                              {inc.aiSummary.hypothesis}
                            </p>
                          )}

                          {inc.aiSummary.observedFacts && inc.aiSummary.observedFacts.length > 0 && (
                            <div>
                              <strong className="text-xs uppercase tracking-wide text-slate-400">
                                Observed Facts
                              </strong>
                              <ul className="mt-1.5 list-disc space-y-1 pl-5 text-sm text-slate-300">
                                {inc.aiSummary.observedFacts.map((fact, idx) => (
                                  <li key={idx}>{fact}</li>
                                ))}
                              </ul>
                            </div>
                          )}
                        </div>
                      ) : (
                        <p className="text-sm italic text-slate-400">
                          No AI summary recorded for this incident yet.
                        </p>
                      )}

                      {/* Audit Trail */}
                      <div>
                        <div className="mb-2 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-400">
                          <Lock size={13} />
                          Immutable Audit Trail
                        </div>
                        <div className="flex flex-col gap-2">
                          {inc.auditTrail.map((entry, idx) => (
                            <div
                              key={idx}
                              className="rounded-lg bg-slate-800/80 px-3.5 py-2.5 text-xs"
                            >
                              <div className="flex flex-wrap items-center gap-2">
                                <span className="font-semibold text-slate-100">{entry.action}</span>
                                <span className="text-sky-400">by {entry.actor}</span>
                                <span className="text-slate-400">
                                  {new Date(entry.timestamp).toLocaleTimeString()}
                                </span>
                              </div>
                              {entry.details && (
                                <p className="mt-1 text-slate-300">{entry.details}</p>
                              )}
                              {(entry.webhookStatus || entry.redisBlockVerified !== undefined) && (
                                <p className="mt-1 text-slate-300">
                                  {entry.executedAction && <>Action: {entry.executedAction} · </>}
                                  {entry.redisBlockVerified !== undefined && (
                                    <>
                                      Redis Block:{' '}
                                      {entry.redisBlockVerified ? 'Verified' : 'Skipped'} ·{' '}
                                    </>
                                  )}
                                  {entry.webhookStatus && <>Webhook: {entry.webhookStatus}</>}
                                </p>
                              )}
                            </div>
                          ))}
                        </div>
                      </div>

                      {/* Actions */}
                      {canAct && (
                        <div className="flex flex-wrap gap-2.5 pt-1">
                          <button
                            disabled={actionLoadingId === inc.id}
                            onClick={(e) => {
                              e.stopPropagation();
                              handleApprove(inc.id);
                            }}
                            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg bg-emerald-500 px-4 py-2 text-sm font-semibold text-slate-950 transition hover:bg-emerald-400 disabled:cursor-not-allowed disabled:opacity-60"
                          >
                            <CheckCircle2 size={16} />
                            {actionLoadingId === inc.id ? 'Enforcing...' : 'Approve & Enforce'}
                          </button>
                          <button
                            disabled={actionLoadingId === inc.id}
                            onClick={(e) => {
                              e.stopPropagation();
                              handleDismiss(inc.id);
                            }}
                            className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-800 px-4 py-2 text-sm font-semibold text-slate-200 transition hover:bg-slate-700 disabled:cursor-not-allowed disabled:opacity-60"
                          >
                            <XCircle size={16} />
                            Dismiss False Alarm
                          </button>
                        </div>
                      )}
                    </div>
                  )}
                </article>
              );
            })
          )}
        </main>
      </div>
    </div>
  );
}
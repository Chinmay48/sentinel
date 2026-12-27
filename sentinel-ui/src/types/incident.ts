export type IncidentStatus =
  | 'OPEN'
  | 'INVESTIGATING'
  | 'AWAITING_APPROVAL'
  | 'RESOLVED'
  | 'DISMISSED';

export type Severity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export interface AiSummary {
  rootCauseLayer?: string;
  observedFacts?: string[];
  hypothesis?: string;
}

export interface AuditEntry {
  timestamp: string;
  actor: string;
  action: string;
  details?: string;
  executedAction?: string;
  target?: string;
  redisBlockVerified?: boolean;
  webhookStatus?: string;
  confidenceScore?: number;
  recommendedAction?: string;
  reason?: string;
}

export interface Incident {
  id: number;
  appId: number;
  appName: string;
  triggerRule: string;
  severity: Severity;
  confidenceScore: number | null;
  status: IncidentStatus;
  aiSummary: AiSummary | null;
  recommendedAction: string | null;
  targetIdentifier: string;
  auditTrail: AuditEntry[];
  createdAt: string;
  resolvedAt: string | null;
}
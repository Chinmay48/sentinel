import type { Incident } from '../types/incident';

const BASE_URL = 'http://localhost:8080/api/v1/incidents';

export async function fetchIncidents(): Promise<Incident[]> {
  const res = await fetch(BASE_URL);
  if (!res.ok) throw new Error(`Failed to fetch incidents (${res.status})`);
  return res.json();
}

export async function approveIncident(
  id: number,
  operator = 'chinmay'
): Promise<Incident> {
  const res = await fetch(`${BASE_URL}/${id}/approve`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ operator }),
  });
  if (!res.ok) throw new Error(`Failed to approve incident #${id} (${res.status})`);
  return res.json();
}

export async function dismissIncident(
  id: number,
  reason = 'Confirmed false alarm',
  operator = 'chinmay'
): Promise<Incident> {
  const res = await fetch(`${BASE_URL}/${id}/dismiss`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ operator, reason }),
  });
  if (!res.ok) throw new Error(`Failed to dismiss incident #${id} (${res.status})`);
  return res.json();
}
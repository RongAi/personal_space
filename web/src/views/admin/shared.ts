import { isAxiosError } from 'axios'
import type { ContentStatus, ContentType } from '@/api/content'

export const contentTypeMeta: Record<
  ContentType,
  { label: string; shortLabel: string; path: string; icon: string; description: string; tone: string }
> = {
  BOOK: {
    label: '书籍管理',
    shortLabel: '书籍',
    path: '/admin/contents/book',
    icon: '▤',
    description: '维护书籍信息、摘要与正文',
    tone: 'book',
  },
  JOURNAL: {
    label: '日刊管理',
    shortLabel: '日刊',
    path: '/admin/contents/journal',
    icon: '✎',
    description: '维护日刊内容与发布状态',
    tone: 'journal',
  },
  QUOTE: {
    label: '金句库',
    shortLabel: '金句',
    path: '/admin/contents/quote',
    icon: '❝',
    description: '维护金句正文与来源',
    tone: 'quote',
  },
  PLAN_TEMPLATE: {
    label: '计划模板',
    shortLabel: '模板',
    path: '/admin/contents/template',
    icon: '◫',
    description: '维护计划模板与建议时长',
    tone: 'template',
  },
}

export const contentTypeOrder: ContentType[] = ['BOOK', 'JOURNAL', 'QUOTE', 'PLAN_TEMPLATE']

export const statusLabels: Record<ContentStatus, string> = {
  DRAFT: '草稿',
  PENDING: '待审批',
  REJECTED: '已驳回',
  PUBLISHED: '已发布',
  ARCHIVED: '已下架',
}

export function statusLabel(status?: ContentStatus): string {
  return status ? statusLabels[status] : '—'
}

export function statusClass(status: ContentStatus): string {
  return `status-${status.toLowerCase()}`
}

export function eventTypeLabel(eventType: string): string {
  const labels: Record<string, string> = {
    CREATED: '创建',
    UPDATED: '编辑',
    SUBMITTED: '提交审批',
    WITHDRAWN: '撤回',
    APPROVED: '审批通过',
    REJECTED: '审批驳回',
    PUBLISHED: '发布',
    ARCHIVED: '下架',
    DELETED: '删除',
  }
  return labels[eventType] || eventType
}

export function formatDateTime(value?: string): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  })
}

export function getErrorMessage(error: unknown, fallback: string): string {
  if (isAxiosError<{ message?: string }>(error)) {
    return error.response?.data?.message || error.message || fallback
  }
  if (error instanceof Error && error.message) return error.message
  return fallback
}

export function getErrorStatus(error: unknown): number | undefined {
  return isAxiosError(error) ? error.response?.status : undefined
}

export function formatExtraValue(value: unknown): string {
  if (value === null || value === undefined || value === '') return '—'
  if (typeof value === 'string') return value
  if (typeof value === 'number' || typeof value === 'boolean') return String(value)
  try {
    return JSON.stringify(value)
  } catch {
    return String(value)
  }
}

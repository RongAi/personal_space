export interface ExecutionRecord {
  id: string
  date: string
  facts: string
  metrics: string[]
  createdAt: string
  updatedAt: string
}

export interface CustomGoal {
  id: string
  title: string
  targetDate: string
  description: string
  completed: boolean
  createdAt: string
  updatedAt: string
  completedAt?: string
}

export type PersistCollection<T> = (items: T[]) => Promise<boolean>

export function todayISO(): string {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}

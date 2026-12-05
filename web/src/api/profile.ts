import http from './http'

/** 现状档案分节键。 */
export type ProfileSectionKey = 'situation' | 'identity' | 'runway' | 'assets' | 'goals' | 'behavior'

/** 低谷性质。 */
export interface ProfileSituation {
  causes: string[]
  durationMonths: number | null
  painPoints: string[]
  impactSleep: string | null
  impactAppetite: string | null
  impactEnergy: string | null
  impactMood: string | null
  survivalRisk: string | null
  crisisFlags: string[]
  summary: string | null
}

/** 身份与硬约束。 */
export interface ProfileIdentity {
  identityStage: string | null
  age: number | null
  educationLevel: string | null
  majorDomain: string | null
  city: string | null
  willingRelocate: string | null
  workYears: number | null
  industryRole: string | null
  schoolTier: string | null
  scheduleLock: string | null
  careResponsibilities: string[]
  bodyState: string | null
  healthLimits: string | null
}

/** 跑道与现金。 */
export interface ProfileRunway {
  cashRunwayMonths: number | null
  monthlyExpense: number | null
  freeHoursWeekday: number | null
  freeHoursWeekend: number | null
  monthlyIncome: number | null
  monthlyDebtPayment: number | null
  debtTotal: number | null
  discretionaryBudget: number | null
  incomeStability: string | null
}

/** 能真帮上忙的人。 */
export interface ProfileContact {
  name: string | null
  relation: string | null
  supportType: string | null
  note: string | null
}

/** 可量化目标。 */
export interface ProfileMetric {
  dimension: string | null
  current: string | null
  target: string | null
  unit: string | null
}

/** 存量资产。 */
export interface ProfileAssets {
  skills: string[]
  certificates: string[]
  works: string[]
  pastWins: string[]
  successPattern: string | null
  contacts: ProfileContact[]
  timeSensitiveAssets: string[]
  platformResources: string | null
  familySupport: string | null
}

/** 目标口径。 */
export interface ProfileGoals {
  surpassDefinition: string | null
  horizonMonths: number | null
  referenceGroup: string | null
  referenceLevel: string | null
  targetMetrics: ProfileMetric[]
  directions: string[]
  directionNote: string | null
  desiredPace: string | null
}

/** 行为模式。 */
export interface ProfileBehavior {
  pastAttempts: string | null
  failurePatterns: string[]
  focusWindow: string | null
  disciplineStyle: string | null
  motivationStyle: string | null
  riskTolerance: string | null
  cannotLose: string | null
}

/** 六组现状档案。 */
export interface ProfilePayload {
  situation: ProfileSituation
  identity: ProfileIdentity
  runway: ProfileRunway
  assets: ProfileAssets
  goals: ProfileGoals
  behavior: ProfileBehavior
}

/** 服务端推导结果。 */
export interface ProfileDerived {
  completeness: { total: number; sections: Record<string, number> }
  stage: { code: string; label: string; reason: string; provisional: boolean }
  risks: Array<{ code: string; level: string; label: string; message: string }>
  firstStep: { code: string; title: string; action: string }
  missingRequired: Array<{ group: string; field: string; label: string }>
  promptReady: boolean
}

/** 档案响应。 */
export interface ProfileView {
  subject: string
  version: number
  updatedAt: string | null
  profile: ProfilePayload
  derived: ProfileDerived
}

/** 枚举项。 */
export interface ProfileOption {
  code: string
  label: string
}

/** 字段元数据。 */
export interface ProfileFieldMeta {
  key: string
  label: string
  type: 'text' | 'number' | 'enum' | 'multi' | 'list' | 'contact' | 'metric'
  required: boolean
  min: number | null
  max: number | null
  maxLength: number | null
  maxItems: number | null
  optionsKey: string | null
}

/** 分组元数据。 */
export interface ProfileSectionMeta {
  key: ProfileSectionKey
  label: string
  weight: number
  fields: ProfileFieldMeta[]
}

/** options 接口响应。 */
export interface ProfileOptions {
  sections: ProfileSectionMeta[]
  enums: Record<string, ProfileOption[]>
  stages: ProfileOption[]
  riskLevels: ProfileOption[]
}

/** 空档案，与后端 empty() 结构一致。 */
export function emptyProfile(): ProfilePayload {
  return {
    situation: {
      causes: [], durationMonths: null, painPoints: [],
      impactSleep: 'NONE', impactAppetite: 'NONE', impactEnergy: 'NONE', impactMood: 'NONE',
      survivalRisk: null, crisisFlags: [], summary: null,
    },
    identity: {
      identityStage: null, age: null, educationLevel: null, majorDomain: null, city: null,
      willingRelocate: null, workYears: null, industryRole: null, schoolTier: null,
      scheduleLock: null, careResponsibilities: [], bodyState: null, healthLimits: null,
    },
    runway: {
      cashRunwayMonths: null, monthlyExpense: null, freeHoursWeekday: null, freeHoursWeekend: null,
      monthlyIncome: null, monthlyDebtPayment: null, debtTotal: null,
      discretionaryBudget: null, incomeStability: null,
    },
    assets: {
      skills: [], certificates: [], works: [], pastWins: [],
      successPattern: null, contacts: [], timeSensitiveAssets: [],
      platformResources: null, familySupport: null,
    },
    goals: {
      surpassDefinition: null, horizonMonths: null, referenceGroup: null, referenceLevel: null,
      targetMetrics: [], directions: [], directionNote: null, desiredPace: null,
    },
    behavior: {
      pastAttempts: null, failurePatterns: [], focusWindow: null,
      disciplineStyle: null, motivationStyle: null, riskTolerance: null, cannotLose: null,
    },
  }
}

/** 读取本人档案与推导结果。 */
export async function fetchProfile(): Promise<ProfileView> {
  const { data } = await http.get<ProfileView>('/restart/profile')
  return data
}

/** 保存本人档案，version 用于乐观锁。 */
export async function saveProfile(version: number, profile: ProfilePayload): Promise<ProfileView> {
  const { data } = await http.put<ProfileView>('/restart/profile', { version, profile })
  return data
}

/** 清空本人档案。 */
export async function resetProfile(): Promise<ProfileView> {
  const { data } = await http.post<ProfileView>('/restart/profile/reset')
  return data
}

/** 导出可粘贴给大模型的纯文本摘要。 */
export async function exportProfileText(): Promise<string> {
  const { data } = await http.get<string>('/restart/profile/export', { responseType: 'text' })
  return data
}

/** 字段与枚举字典。 */
export async function fetchProfileOptions(): Promise<ProfileOptions> {
  const { data } = await http.get<ProfileOptions>('/restart/profile/options')
  return data
}

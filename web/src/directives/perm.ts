import type { Directive, DirectiveBinding } from 'vue'
import { usePermissionStore } from '@/stores/permission'

/**
 * v-perm="'sso:app:create'" 或 v-perm="['a:b:c','d:e:f']"（ANY 语义）。
 * 仅控制显隐；后端 @RequirePermission 为最终裁决。
 */
export const perm: Directive<HTMLElement, string | string[]> = {
  mounted(el, binding) {
    apply(el, binding)
  },
  updated(el, binding) {
    apply(el, binding)
  },
}

function apply(el: HTMLElement, binding: DirectiveBinding<string | string[]>): void {
  const store = usePermissionStore()
  const allowed = store.can(binding.value)
  el.style.display = allowed ? '' : 'none'
  el.setAttribute('aria-hidden', allowed ? 'false' : 'true')
}

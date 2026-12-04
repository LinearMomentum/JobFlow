import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import i18n from '@/i18n'
import { LOCALE_STORAGE_KEY, normalizeLocale, type UiLocale } from '@/utils/locale'

export const useUiStore = defineStore('ui', () => {
  const locale = ref<UiLocale>(normalizeLocale(localStorage.getItem(LOCALE_STORAGE_KEY)))
  const isJapanese = computed(() => locale.value === 'ja-JP')

  function setLocale(next: UiLocale) {
    locale.value = next
    localStorage.setItem(LOCALE_STORAGE_KEY, next)
    i18n.global.locale.value = next
    document.documentElement.lang = next
  }

  function toggleLocale() {
    setLocale(locale.value === 'zh-CN' ? 'ja-JP' : 'zh-CN')
  }

  return {
    locale,
    isJapanese,
    setLocale,
    toggleLocale
  }
})

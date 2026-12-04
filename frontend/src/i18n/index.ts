import { createI18n } from 'vue-i18n'

import jaJP from '@/locales/ja-JP'
import zhCN from '@/locales/zh-CN'
import { LOCALE_STORAGE_KEY, normalizeLocale } from '@/utils/locale'

const locale = normalizeLocale(localStorage.getItem(LOCALE_STORAGE_KEY))
document.documentElement.lang = locale

const i18n = createI18n({
  legacy: false,
  globalInjection: true,
  locale,
  fallbackLocale: 'zh-CN',
  messages: {
    'zh-CN': zhCN,
    'ja-JP': jaJP
  }
})

export default i18n

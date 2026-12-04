<script setup lang="ts">
import { computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'

import { useUiStore } from '@/stores/ui'

const route = useRoute()
const { t } = useI18n()
const ui = useUiStore()

const navItems = [
  { path: '/projects', labelKey: 'nav.projects' },
  { path: '/mock', labelKey: 'nav.mock' },
  { path: '/bank', labelKey: 'nav.bank' },
  { path: '/qualifications', labelKey: 'nav.qualifications' },
  { path: '/settings/ai', labelKey: 'nav.settings' }
]

const activePath = computed(() => {
  const matched = navItems.find(
    (item) => route.path === item.path || route.path.startsWith(`${item.path}/`)
  )
  return matched?.path ?? '/projects'
})

const pageTitle = computed(() => {
  const titleKey = route.meta.titleKey
  return typeof titleKey === 'string' ? t(titleKey) : t('app.name')
})

function onLocaleChange(value: string | number | boolean | undefined) {
  if (value === 'zh-CN' || value === 'ja-JP') {
    ui.setLocale(value)
  }
}

watch(
  [pageTitle, () => ui.locale],
  () => {
    document.title = `${pageTitle.value} · JobFlow`
  },
  { immediate: true }
)
</script>

<template>
  <el-container class="app-shell">
    <el-aside width="248px" class="app-sidebar">
      <div class="brand">
        <div class="brand-mark">JF</div>
        <div>
          <div class="brand-name">{{ t('app.name') }}</div>
          <div class="brand-subtitle">{{ t('app.subtitle') }}</div>
        </div>
      </div>

      <el-menu
        :default-active="activePath"
        router
        class="app-menu"
        background-color="transparent"
        text-color="#cbd5e1"
        active-text-color="#ffffff"
      >
        <el-menu-item v-for="item in navItems" :key="item.path" :index="item.path">
          {{ t(item.labelKey) }}
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container class="app-main">
      <el-header class="app-header">
        <div class="header-title">{{ pageTitle }}</div>
        <el-select
          :model-value="ui.locale"
          class="locale-select"
          size="small"
          @update:model-value="onLocaleChange"
        >
          <el-option :label="t('common.chinese')" value="zh-CN" />
          <el-option :label="t('common.japanese')" value="ja-JP" />
        </el-select>
      </el-header>

      <el-main class="app-content">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

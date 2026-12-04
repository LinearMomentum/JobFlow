<script setup lang="ts">
import { computed } from 'vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import ja from 'element-plus/es/locale/lang/ja'
import { useUiStore } from '@/stores/ui'

const ui = useUiStore()
const elementLocale = computed(() => (ui.locale === 'ja-JP' ? ja : zhCn))
</script>

<template>
  <el-config-provider :locale="elementLocale">
    <router-view />
  </el-config-provider>
</template>

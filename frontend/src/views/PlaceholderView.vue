<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'

import PageHeader from '@/components/common/PageHeader.vue'

const route = useRoute()
const { t } = useI18n()

const title = computed(() => {
  const titleKey = route.meta.titleKey
  return typeof titleKey === 'string' ? t(titleKey) : t('placeholder.title')
})
</script>

<template>
  <section class="page">
    <PageHeader :title="title" :subtitle="t('placeholder.description')" />

    <el-card shadow="never" class="placeholder-card">
      <el-empty :description="t('placeholder.description')" />
    </el-card>
  </section>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()
</script>

<template>
  <div class="not-found">
    <el-result icon="warning" title="404" :sub-title="t('page.notFound')">
      <template #extra>
        <el-button type="primary" @click="router.push('/projects')">
          {{ t('common.back') }}
        </el-button>
      </template>
    </el-result>
  </div>
</template>

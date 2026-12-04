<script setup lang="ts">
import { useI18n } from 'vue-i18n'

import QuestionRichText from '@/components/common/QuestionRichText.vue'
import type { QuestionPassage } from '@/types/bank'

defineProps<{
  passage: QuestionPassage
}>()

const { t } = useI18n()
</script>

<template>
  <div class="question-passage-block">
    <div class="question-passage-label">{{ t('bank.passage.label') }}</div>
    <QuestionRichText
      :text="passage.text || ''"
      :image-urls="passage.imageUrls"
    />
  </div>
</template>

<style scoped>
.question-passage-block {
  margin-bottom: 18px;
  padding: 16px 18px;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
}

.question-passage-label {
  margin-bottom: 10px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--el-text-color-secondary);
}
</style>

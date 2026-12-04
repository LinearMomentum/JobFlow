<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { bankApi } from '@/api/bank'
import {
  isExamCode,
  isVisibleExamCode,
  type ExamCode,
  type PracticeMode,
  type QuestionCategoryItem
} from '@/types/bank'
import { errorMessage } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const examCode = computed<ExamCode | null>(() => {
  const value = String(route.query.exam ?? '')
  return isExamCode(value) && isVisibleExamCode(value) ? value : null
})

const loading = ref(true)
const loadError = ref('')
const categories = ref<QuestionCategoryItem[]>([])
const mode = ref<Exclude<PracticeMode, 'wrong'>>('random')
const category = ref('')

const hasCategories = computed(() => categories.value.length > 0)
const canStart = computed(
  () => mode.value === 'random' || Boolean(category.value)
)

async function load() {
  if (!examCode.value) {
    await router.replace('/bank')
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    const result = await bankApi.categories(examCode.value)
    categories.value = result.items
    if (result.items.length === 0) {
      mode.value = 'random'
      category.value = ''
    }
  } catch (error) {
    loadError.value = errorMessage(error, t('bank.setup.loadFailed'))
  } finally {
    loading.value = false
  }
}

function onModeChange(value: unknown) {
  if (value === 'random' || value === 'category') {
    mode.value = value
    if (value === 'random') {
      category.value = ''
    }
  }
}

function startPractice() {
  if (!examCode.value) {
    return
  }
  if (mode.value === 'category' && !category.value) {
    ElMessage.warning(t('bank.setup.categoryRequired'))
    return
  }
  router.push({
    path: '/bank/practice',
    query: {
      exam: examCode.value,
      mode: mode.value,
      category: mode.value === 'category' ? category.value : undefined,
      limit: 500
    }
  })
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader
      :title="t('bank.setup.title')"
      :subtitle="examCode ? t('bank.setup.subtitle', { exam: t(`bank.exam.${examCode}`) }) : ''"
    >
      <template #actions>
        <el-button @click="router.push('/bank')">{{ t('bank.backHome') }}</el-button>
      </template>
    </PageHeader>

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
    >
      <template #default>
        <el-button size="small" @click="load">{{ t('common.retry') }}</el-button>
      </template>
    </el-alert>

    <el-card v-else v-loading="loading" shadow="never" class="page-card">
      <div class="practice-setup">
        <div class="form-section">
          <h3>{{ t('bank.setup.mode') }}</h3>
          <el-radio-group :model-value="mode" @update:model-value="onModeChange">
            <el-radio value="random" border>{{ t('bank.setup.random') }}</el-radio>
            <el-radio v-if="hasCategories" value="category" border>
              {{ t('bank.setup.category') }}
            </el-radio>
          </el-radio-group>
          <p v-if="!hasCategories" class="hint">{{ t('bank.setup.noCategories') }}</p>
        </div>

        <div v-if="mode === 'category' && hasCategories" class="form-section">
          <h3>{{ t('bank.setup.categoryLabel') }}</h3>
          <el-select
            v-model="category"
            :placeholder="t('bank.setup.categoryPlaceholder')"
            class="category-select"
          >
            <el-option
              v-for="item in categories"
              :key="item.category"
              :label="`${item.category}（${item.questionCount}）`"
              :value="item.category"
            />
          </el-select>
        </div>

        <el-alert type="info" :closable="false" show-icon>
          {{ t('bank.setup.hint') }}
        </el-alert>

        <div class="form-actions-bar">
          <el-button type="primary" :disabled="!canStart" @click="startPractice">
            {{ t('bank.setup.start') }}
          </el-button>
        </div>
      </div>
    </el-card>
  </section>
</template>

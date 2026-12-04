<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import MathText from '@/components/common/MathText.vue'
import QuestionPassageBlock from '@/components/common/QuestionPassageBlock.vue'
import QuestionRichText from '@/components/common/QuestionRichText.vue'
import { bankApi } from '@/api/bank'
import {
  isExamCode,
  isVisibleExamCode,
  type ExamCode,
  type QuestionDetail,
  type WrongItem
} from '@/types/bank'
import { formatDateTime } from '@/utils/date'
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
const items = ref<WrongItem[]>([])
const total = ref(0)
const pageState = reactive({ page: 1, pageSize: 20 })

const viewVisible = ref(false)
const viewLoading = ref(false)
const viewDetail = ref<QuestionDetail | null>(null)

const detailOptions = computed(() => {
  if (!viewDetail.value) {
    return []
  }
  const values = viewDetail.value.options?.length
    ? viewDetail.value.options
    : [
        viewDetail.value.optionA,
        viewDetail.value.optionB,
        viewDetail.value.optionC,
        viewDetail.value.optionD
      ]
  return values
    .filter((text) => Boolean(text))
    .map((text, index) => ({
      key: String.fromCharCode(65 + index),
      text
    }))
})

async function load() {
  if (!examCode.value) {
    await router.replace('/bank')
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    const result = await bankApi.listWrongItems({
      examCode: examCode.value,
      page: pageState.page,
      pageSize: pageState.pageSize
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    loadError.value = errorMessage(error, t('bank.wrong.loadFailed'))
  } finally {
    loading.value = false
  }
}

function onPageChange(page: number) {
  pageState.page = page
  load()
}

function redoWrongItems() {
  if (!examCode.value) {
    return
  }
  router.push({
    path: '/bank/practice',
    query: { exam: examCode.value, mode: 'wrong', limit: 500 }
  })
}

async function openDetail(row: any) {
  viewVisible.value = true
  viewLoading.value = true
  viewDetail.value = null
  try {
    viewDetail.value = await bankApi.getQuestion(row.questionId)
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.wrong.detailFailed')))
    viewVisible.value = false
  } finally {
    viewLoading.value = false
  }
}

async function removeItem(row: any) {
  try {
    await ElMessageBox.confirm(
      t('bank.wrong.removeConfirm'),
      t('bank.wrong.removeTitle'),
      {
        type: 'warning',
        confirmButtonText: t('common.delete'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  try {
    await bankApi.deleteWrongItem(row.id)
    ElMessage.success(t('bank.wrong.removed'))
    if (items.value.length === 1 && pageState.page > 1) {
      pageState.page--
    }
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.wrong.loadFailed')))
  }
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader
      :title="t('bank.wrong.title')"
      :subtitle="examCode
        ? t('bank.wrong.subtitle', { exam: t(`bank.exam.${examCode}`) })
        : ''"
    >
      <template #actions>
        <el-button @click="router.push('/bank')">{{ t('bank.backHome') }}</el-button>
        <el-button type="primary" :disabled="total === 0" @click="redoWrongItems">
          {{ t('bank.wrong.redo') }}
        </el-button>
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

    <el-card v-else shadow="never" class="page-card">
      <el-table v-loading="loading" :data="items">
        <el-table-column :label="t('bank.wrong.columns.question')" min-width="320">
          <template #default="{ row }">
            <div class="wrong-question-cell">{{ row.questionText }}</div>
          </template>
        </el-table-column>
        <el-table-column :label="t('bank.wrong.columns.category')" width="180">
          <template #default="{ row }">
            <el-tag v-if="row.category" effect="light">{{ row.category }}</el-tag>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column :label="t('bank.wrong.columns.createdAt')" width="180">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('bank.wrong.columns.actions')" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">
              {{ t('bank.wrong.view') }}
            </el-button>
            <el-button link type="danger" @click="removeItem(row)">
              {{ t('bank.wrong.remove') }}
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty :description="t('bank.wrong.empty')">
            <p class="muted">{{ t('bank.wrong.emptyHint') }}</p>
          </el-empty>
        </template>
      </el-table>

      <div v-if="total > 0" class="pagination-bar">
        <el-pagination
          :current-page="pageState.page"
          :page-size="pageState.pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="onPageChange"
        />
      </div>
    </el-card>

    <el-dialog
      v-model="viewVisible"
      :title="t('bank.wrong.viewTitle')"
      width="720px"
    >
      <div v-loading="viewLoading">
        <template v-if="viewDetail">
          <div class="practice-meta">
            <el-tag effect="light">{{ t(`bank.exam.${viewDetail.examCode}`) }}</el-tag>
            <el-tag v-if="viewDetail.category" type="info" effect="light">
              {{ viewDetail.category }}
            </el-tag>
          </div>
          <QuestionPassageBlock
            v-if="viewDetail.passage"
            :passage="viewDetail.passage"
          />
          <div class="wrong-detail-question">
            <QuestionRichText
              :text="viewDetail.questionText"
              :image-urls="viewDetail.imageUrls"
            />
          </div>
          <div class="wrong-options">
            <div
              v-for="option in detailOptions"
              :key="option.key"
              class="wrong-option"
              :class="{ correct: option.key === viewDetail.answer }"
            >
              <strong>{{ option.key }}.</strong>
              <QuestionRichText :text="option.text" :image-urls="viewDetail.imageUrls" />
            </div>
          </div>
          <p class="practice-correct-answer">
            {{ t('bank.practice.correctAnswer', { answer: viewDetail.answer }) }}
          </p>
          <div v-if="viewDetail.aiExplanation" class="explanation-block">
            <div class="qa-label">
              {{ t('bank.wrong.aiExplanation') }}
              <el-tag size="small" type="success" effect="light">AI</el-tag>
            </div>
            <p class="qa-original">
              <MathText :text="viewDetail.aiExplanation" />
            </p>
          </div>
          <div v-if="viewDetail.explanation" class="explanation-block">
            <div class="qa-label">{{ t('bank.wrong.explanation') }}</div>
            <p class="qa-original">
              <MathText :text="viewDetail.explanation" />
            </p>
          </div>
          <p v-if="!viewDetail.aiExplanation && !viewDetail.explanation" class="hint">
            {{ t('bank.wrong.noExplanation') }}
          </p>
        </template>
      </div>
    </el-dialog>
  </section>
</template>

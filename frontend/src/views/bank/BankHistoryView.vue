<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { bankApi } from '@/api/bank'
import type { PageResponse } from '@/types/api'
import {
  EXAM_CODES,
  isVisibleExamCode,
  type ExamCode,
  type PracticeSessionDetail,
  type PracticeSessionSummary,
  type PracticeStats
} from '@/types/bank'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'

const router = useRouter()
const { t } = useI18n()

const activeTab = ref<'stats' | 'history'>('stats')
const loading = ref(true)
const loadError = ref('')
const stats = ref<PracticeStats | null>(null)
const history = ref<PageResponse<PracticeSessionSummary> | null>(null)
const examFilter = ref<ExamCode | ''>('')
const categoryExam = ref<ExamCode>('ap')
const pageState = reactive({ page: 1, pageSize: 20 })

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<PracticeSessionDetail | null>(null)

const visibleExams = computed(() =>
  EXAM_CODES.filter((examCode) => isVisibleExamCode(examCode))
)
const examStats = computed(() =>
  (stats.value?.exams ?? []).filter((item) => isVisibleExamCode(item.examCode))
)
const categoryStats = computed(() =>
  (stats.value?.categories ?? []).filter(
    (item) => isVisibleExamCode(item.examCode) && item.examCode === categoryExam.value
  )
)
const historyItems = computed(() =>
  (history.value?.items ?? []).filter((item) => isVisibleExamCode(item.examCode))
)
const historyTotal = computed(() => history.value?.total ?? 0)

function examLabel(examCode: string): string {
  return t(`bank.exam.${examCode}`)
}

function modeLabel(mode: string): string {
  return t(`bank.history.mode.${mode}`)
}

function statusLabel(status: string): string {
  return t(`bank.history.status.${status}`)
}

function statusTagType(status: string): 'success' | 'warning' {
  return status === 'completed' ? 'success' : 'warning'
}

function categoryLabel(category: string | null): string {
  return category || t('bank.history.uncategorized')
}

function formatRate(rate: number): string {
  return `${(rate * 100).toFixed(1)}%`
}

function answerLabel(letter: string, text: string | null): string {
  return text ? `${letter}. ${text}` : letter
}

async function loadStats() {
  stats.value = await bankApi.stats()
}

async function loadHistory() {
  history.value = await bankApi.listSessions({
    examCode: examFilter.value || undefined,
    page: pageState.page,
    pageSize: pageState.pageSize
  })
}

async function loadAll() {
  loading.value = true
  loadError.value = ''
  try {
    await Promise.all([loadStats(), loadHistory()])
  } catch (error) {
    loadError.value = errorMessage(error, t('bank.history.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function onExamFilterChange() {
  pageState.page = 1
  try {
    await loadHistory()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.history.loadFailed')))
  }
}

async function onPageChange(page: number) {
  pageState.page = page
  try {
    await loadHistory()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.history.loadFailed')))
  }
}

async function openDetail(row: any) {
  const session = row as PracticeSessionSummary
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await bankApi.getSession(session.id)
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.history.detailLoadFailed')))
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

async function endSession(row: any) {
  const session = row as PracticeSessionSummary
  try {
    await ElMessageBox.confirm(
      t('bank.history.endConfirm'),
      t('bank.history.actions.end'),
      {
        type: 'warning',
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  try {
    await bankApi.endSession(session.id)
    ElMessage.success(t('bank.history.ended'))
    if (detail.value?.session.id === session.id) {
      detailVisible.value = false
    }
    await loadAll()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.history.endFailed')))
  }
}

onMounted(loadAll)
</script>

<template>
  <section class="page">
    <PageHeader
      :title="t('bank.history.title')"
      :subtitle="t('bank.history.subtitle')"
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
        <el-button size="small" @click="loadAll">{{ t('common.retry') }}</el-button>
      </template>
    </el-alert>

    <el-card v-else v-loading="loading" shadow="never" class="page-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane :label="t('bank.history.tabs.stats')" name="stats">
          <div class="stats-section">
            <div class="section-head">
              <div>
                <h3>{{ t('bank.history.stats.examTitle') }}</h3>
                <p class="section-sub">{{ t('bank.history.stats.examHint') }}</p>
              </div>
            </div>
            <el-table :data="examStats" class="stats-table">
              <el-table-column :label="t('bank.history.columns.exam')" min-width="150">
                <template #default="{ row }">{{ examLabel(row.examCode) }}</template>
              </el-table-column>
              <el-table-column
                prop="totalQuestions"
                :label="t('bank.history.columns.total')"
                width="100"
              />
              <el-table-column
                prop="practicedQuestions"
                :label="t('bank.history.columns.practiced')"
                width="100"
              />
              <el-table-column
                prop="unseenQuestions"
                :label="t('bank.history.columns.unseen')"
                width="100"
              />
              <el-table-column :label="t('bank.history.columns.coverage')" width="110">
                <template #default="{ row }">{{ formatRate(row.coverageRate) }}</template>
              </el-table-column>
              <el-table-column
                prop="totalAnswers"
                :label="t('bank.history.columns.answers')"
                width="110"
              />
              <el-table-column :label="t('bank.history.columns.accuracy')" width="110">
                <template #default="{ row }">{{ formatRate(row.accuracyRate) }}</template>
              </el-table-column>
            </el-table>
          </div>

          <div class="stats-section">
            <div class="section-head">
              <div>
                <h3>{{ t('bank.history.stats.categoryTitle') }}</h3>
                <p class="section-sub">{{ t('bank.history.stats.categoryHint') }}</p>
              </div>
            </div>
            <el-radio-group v-model="categoryExam" class="category-exam-tabs">
              <el-radio-button
                v-for="examCode in visibleExams"
                :key="examCode"
                :value="examCode"
              >
                {{ examLabel(examCode) }}
              </el-radio-button>
            </el-radio-group>
            <el-table :data="categoryStats" class="stats-table">
              <el-table-column :label="t('bank.history.columns.category')" min-width="220">
                <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
              </el-table-column>
              <el-table-column
                prop="totalQuestions"
                :label="t('bank.history.columns.total')"
                width="100"
              />
              <el-table-column
                prop="practicedQuestions"
                :label="t('bank.history.columns.practiced')"
                width="100"
              />
              <el-table-column :label="t('bank.history.columns.coverage')" width="110">
                <template #default="{ row }">{{ formatRate(row.coverageRate) }}</template>
              </el-table-column>
              <el-table-column
                prop="totalAnswers"
                :label="t('bank.history.columns.answers')"
                width="110"
              />
              <el-table-column :label="t('bank.history.columns.accuracy')" width="110">
                <template #default="{ row }">{{ formatRate(row.accuracyRate) }}</template>
              </el-table-column>
            </el-table>
          </div>
        </el-tab-pane>

        <el-tab-pane :label="t('bank.history.tabs.history')" name="history">
          <div class="history-toolbar">
            <el-select
              v-model="examFilter"
              clearable
              :placeholder="t('bank.history.filterAllExams')"
              class="exam-filter"
              @change="onExamFilterChange"
            >
              <el-option
                v-for="examCode in visibleExams"
                :key="examCode"
                :label="examLabel(examCode)"
                :value="examCode"
              />
            </el-select>
          </div>

          <el-table :data="historyItems">
            <el-table-column :label="t('bank.history.columns.startedAt')" width="170">
              <template #default="{ row }">{{ formatDateTime(row.startedAt) }}</template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.exam')" width="150">
              <template #default="{ row }">{{ examLabel(row.examCode) }}</template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.mode')" width="120">
              <template #default="{ row }">{{ modeLabel(row.mode) }}</template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.category')" min-width="160">
              <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.status')" width="100">
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)" effect="light">
                  {{ statusLabel(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.progress')" width="110">
              <template #default="{ row }">
                {{ row.answeredCount }} / {{ row.questionCount }}
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.result')" width="150">
              <template #default="{ row }">
                {{ row.correctCount }} / {{ row.answeredCount }}
                · {{ formatRate(row.accuracy) }}
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.columns.actions')" width="170" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openDetail(row)">
                  {{ t('bank.history.actions.detail') }}
                </el-button>
                <el-button
                  v-if="row.status === 'in_progress'"
                  link
                  type="warning"
                  @click="endSession(row)"
                >
                  {{ t('bank.history.actions.end') }}
                </el-button>
              </template>
            </el-table-column>

            <template #empty>
              <el-empty :description="t('bank.history.empty')">
                <el-button @click="router.push('/bank')">{{ t('bank.backHome') }}</el-button>
              </el-empty>
            </template>
          </el-table>

          <div v-if="historyTotal > 0" class="pagination-bar">
            <el-pagination
              :current-page="pageState.page"
              :page-size="pageState.pageSize"
              :total="historyTotal"
              layout="total, prev, pager, next"
              @current-change="onPageChange"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-dialog
      v-model="detailVisible"
      :title="t('bank.history.detail.title')"
      width="960px"
    >
      <div v-loading="detailLoading">
        <template v-if="detail">
          <div class="practice-meta">
            <el-tag effect="light">{{ examLabel(detail.session.examCode) }}</el-tag>
            <el-tag type="info" effect="light">{{ modeLabel(detail.session.mode) }}</el-tag>
            <el-tag effect="light">{{ categoryLabel(detail.session.category) }}</el-tag>
            <el-tag :type="statusTagType(detail.session.status)" effect="light">
              {{ statusLabel(detail.session.status) }}
            </el-tag>
            <span class="muted">
              {{ formatDateTime(detail.session.startedAt) }}
              <template v-if="detail.session.endedAt">
                → {{ formatDateTime(detail.session.endedAt) }}
              </template>
            </span>
          </div>
          <p class="hint">
            {{ t('bank.history.detail.summary', {
              answered: detail.session.answeredCount,
              total: detail.session.questionCount,
              correct: detail.session.correctCount,
              accuracy: formatRate(detail.session.accuracy)
            }) }}
          </p>
          <el-table :data="detail.answers">
            <el-table-column :label="t('bank.history.detail.columns.question')" min-width="300">
              <template #default="{ row }">
                <div class="history-question">{{ row.questionText }}</div>
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.detail.columns.category')" width="140">
              <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
            </el-table-column>
            <el-table-column :label="t('bank.history.detail.columns.selected')" width="180">
              <template #default="{ row }">
                {{ answerLabel(row.selectedAnswer, row.selectedOptionText) }}
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.detail.columns.correct')" width="180">
              <template #default="{ row }">
                {{ answerLabel(row.correctAnswer, row.correctOptionText) }}
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.detail.columns.result')" width="90">
              <template #default="{ row }">
                <el-tag :type="row.correct ? 'success' : 'danger'" effect="light">
                  {{ row.correct ? t('bank.history.detail.correct') : t('bank.history.detail.incorrect') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('bank.history.detail.columns.answeredAt')" width="170">
              <template #default="{ row }">{{ formatDateTime(row.answeredAt) }}</template>
            </el-table-column>
          </el-table>
        </template>
      </div>
    </el-dialog>
  </section>
</template>

<style scoped>
.stats-section + .stats-section {
  margin-top: 28px;
}

.exam-filter {
  width: 220px;
}

.category-exam-tabs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.category-exam-tabs :deep(.el-radio-button) {
  margin: 0;
}

.category-exam-tabs :deep(.el-radio-button__inner) {
  min-width: 96px;
  padding: 8px 16px;
  border: 1px solid var(--el-border-color);
  border-left: 1px solid var(--el-border-color);
  border-radius: 8px;
  background: var(--el-bg-color);
  color: var(--el-text-color-regular);
  font-size: 14px;
  font-weight: 500;
  line-height: 1.4;
  box-shadow: none;
  transition: color 0.2s ease, border-color 0.2s ease,
    background-color 0.2s ease, box-shadow 0.2s ease;
}

.category-exam-tabs :deep(.el-radio-button:first-child .el-radio-button__inner),
.category-exam-tabs :deep(.el-radio-button:last-child .el-radio-button__inner) {
  border-radius: 8px;
}

.category-exam-tabs
  :deep(.el-radio-button:not(:first-child) .el-radio-button__inner) {
  border-left: 1px solid var(--el-border-color);
}

.category-exam-tabs :deep(.el-radio-button__inner:hover) {
  color: var(--el-color-primary);
  border-color: var(--el-color-primary-light-5);
}

.category-exam-tabs :deep(.el-radio-button.is-active .el-radio-button__inner),
.category-exam-tabs
  :deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  color: #fff;
  border-color: var(--el-color-primary);
  background: var(--el-color-primary);
  box-shadow: 0 3px 8px rgba(79, 70, 229, 0.22);
}

.category-exam-tabs
  :deep(.el-radio-button__original-radio:focus-visible + .el-radio-button__inner) {
  outline: 2px solid var(--el-color-primary-light-5);
  outline-offset: 2px;
}

.history-toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 14px;
}

.history-question {
  white-space: pre-wrap;
  line-height: 1.6;
}
</style>

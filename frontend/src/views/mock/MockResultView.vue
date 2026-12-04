<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { aiApi } from '@/api/ai'
import { mockApi } from '@/api/mock'
import type { AiConfig } from '@/types/ai'
import type { MockMessage, MockSessionDetail } from '@/types/mock'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'

interface MockQaPair {
  question: MockMessage
  answer: MockMessage
}

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const sessionId = computed(() => Number(route.params.id))
const loading = ref(true)
const loadError = ref('')
const detail = ref<MockSessionDetail | null>(null)
const aiConfig = ref<AiConfig | null>(null)

const feedbackText = ref('')
const feedbackBaseline = ref('')
const reportText = ref('')
const reportBaseline = ref('')
const translationDrafts = ref<Record<number, string>>({})
const translationBaselines = ref<Record<number, string>>({})

const savingFeedback = ref(false)
const savingReport = ref(false)
const savingTranslationId = ref<number | null>(null)
const translating = ref(false)
const retryingFeedback = ref(false)
const retryingReport = ref(false)
const pollTimer = ref<ReturnType<typeof setTimeout> | null>(null)

const aiConfigured = computed(() => aiConfig.value?.configured === true)
const messages = computed<MockMessage[]>(() => detail.value?.messages ?? [])
const answeredCount = computed(
  () => messages.value.filter((message) => message.messageType === 'answer').length
)
const qaPairs = computed<MockQaPair[]>(() => {
  const pairs: MockQaPair[] = []
  let question: MockMessage | null = null
  for (const message of messages.value) {
    if (message.messageType === 'question') {
      question = message
    } else if (question) {
      pairs.push({ question, answer: message })
      question = null
    }
  }
  return pairs
})
const feedbackStatus = computed(() => detail.value?.feedbackStatus ?? 'not_started')
const reportStatus = computed(() => detail.value?.reportStatus ?? 'not_started')
const isGenerating = computed(
  () => feedbackStatus.value === 'generating' || reportStatus.value === 'generating'
)
const feedbackDirty = computed(
  () => feedbackText.value !== feedbackBaseline.value
)
const reportDirty = computed(
  () => reportText.value !== reportBaseline.value
)
const translationDirty = computed(() =>
  qaPairs.value.some(
    (pair) =>
      (translationDrafts.value[pair.answer.id] ?? '')
      !== (translationBaselines.value[pair.answer.id] ?? '')
  )
)
const isDirty = computed(
  () => feedbackDirty.value || reportDirty.value || translationDirty.value
)
const hasTranslations = computed(() =>
  qaPairs.value.some((pair) => Boolean(pair.answer.translatedText))
)

function applyDetail(data: MockSessionDetail) {
  detail.value = data
  if (!feedbackDirty.value) {
    feedbackText.value = data.feedback?.content ?? ''
    feedbackBaseline.value = feedbackText.value
  }
  if (!reportDirty.value) {
    reportText.value = data.report?.content ?? ''
    reportBaseline.value = reportText.value
  }
  syncTranslations(data.messages, !translationDirty.value)
}

function syncTranslations(list: MockMessage[], force: boolean) {
  const nextDrafts: Record<number, string> = { ...translationDrafts.value }
  const nextBaselines: Record<number, string> = { ...translationBaselines.value }
  for (const message of list) {
    if (message.messageType !== 'answer') {
      continue
    }
    const value = message.translatedText ?? ''
    if (force || nextDrafts[message.id] === undefined
      || nextDrafts[message.id] === nextBaselines[message.id]) {
      nextDrafts[message.id] = value
      nextBaselines[message.id] = value
    }
  }
  translationDrafts.value = nextDrafts
  translationBaselines.value = nextBaselines
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [data, config] = await Promise.all([
      mockApi.get(sessionId.value),
      aiApi.getConfig().catch(() => null)
    ])
    aiConfig.value = config
    if (data.status === 'in_progress') {
      await router.replace(`/mock/${sessionId.value}`)
      return
    }
    applyDetail(data)
    if (data.feedbackStatus === 'generating' || data.reportStatus === 'generating') {
      schedulePoll()
    }
  } catch (error) {
    loadError.value = errorMessage(error, t('mock.messages.loadFailed'))
    detail.value = null
  } finally {
    loading.value = false
  }
}

function schedulePoll() {
  clearPoll()
  pollTimer.value = setTimeout(poll, 1500)
}

function clearPoll() {
  if (pollTimer.value) {
    clearTimeout(pollTimer.value)
    pollTimer.value = null
  }
}

async function poll() {
  pollTimer.value = null
  try {
    const data = await mockApi.get(sessionId.value)
    applyDetail(data)
    if (data.feedbackStatus === 'generating' || data.reportStatus === 'generating') {
      schedulePoll()
    }
  } catch {
    schedulePoll()
  }
}

async function saveFeedback() {
  if (!feedbackText.value.trim()) {
    ElMessage.warning(t('mock.result.required'))
    return
  }
  savingFeedback.value = true
  try {
    const saved = await mockApi.updateFeedback(sessionId.value, feedbackText.value.trim())
    if (detail.value) {
      detail.value.feedback = saved
    }
    feedbackText.value = saved.content
    feedbackBaseline.value = saved.content
    ElMessage.success(t('mock.result.saved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.result.saveFailed')))
  } finally {
    savingFeedback.value = false
  }
}

async function saveReport() {
  if (!reportText.value.trim()) {
    ElMessage.warning(t('mock.result.required'))
    return
  }
  savingReport.value = true
  try {
    const saved = await mockApi.updateReport(sessionId.value, reportText.value.trim())
    if (detail.value) {
      detail.value.report = saved
    }
    reportText.value = saved.content
    reportBaseline.value = saved.content
    ElMessage.success(t('mock.result.saved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.result.saveFailed')))
  } finally {
    savingReport.value = false
  }
}

async function translateAnswers() {
  if (answeredCount.value === 0 || !aiConfigured.value || isGenerating.value) {
    return
  }
  if (hasTranslations.value) {
    try {
      await ElMessageBox.confirm(
        t('mock.result.retranslateConfirm'),
        t('mock.result.translate'),
        {
          type: 'warning',
          confirmButtonText: t('common.confirm'),
          cancelButtonText: t('common.cancel')
        }
      )
    } catch {
      return
    }
  }
  translating.value = true
  try {
    const updated = await mockApi.translate(sessionId.value)
    if (detail.value) {
      detail.value.messages = updated
    }
    syncTranslations(updated, true)
    ElMessage.success(t('mock.result.translateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.result.translateFailed')))
  } finally {
    translating.value = false
  }
}

async function saveTranslation(pair: MockQaPair) {
  const value = (translationDrafts.value[pair.answer.id] ?? '').trim()
  if (!value) {
    ElMessage.warning(t('mock.result.translationRequired'))
    return
  }
  savingTranslationId.value = pair.answer.id
  try {
    const updated = await mockApi.updateMessageTranslation(
      sessionId.value,
      pair.answer.id,
      value
    )
    const index = detail.value?.messages.findIndex((message) => message.id === updated.id) ?? -1
    if (detail.value && index >= 0) {
      detail.value.messages[index] = updated
    }
    translationDrafts.value[pair.answer.id] = updated.translatedText ?? ''
    translationBaselines.value[pair.answer.id] = updated.translatedText ?? ''
    ElMessage.success(t('mock.result.translationSaved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.result.saveFailed')))
  } finally {
    savingTranslationId.value = null
  }
}

async function retryTask(type: 'feedback' | 'report') {
  const taskId = type === 'feedback'
    ? detail.value?.feedbackTaskId
    : detail.value?.reportTaskId
  if (!taskId) {
    return
  }
  if (type === 'feedback') {
    retryingFeedback.value = true
  } else {
    retryingReport.value = true
  }
  try {
    await aiApi.retryTask(taskId)
    ElMessage.success(t('mock.result.retrySuccess'))
    await refreshAfterRetry()
    schedulePoll()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.result.retryFailed')))
  } finally {
    retryingFeedback.value = false
    retryingReport.value = false
  }
}

async function refreshAfterRetry() {
  try {
    const data = await mockApi.get(sessionId.value)
    applyDetail(data)
  } catch {
    // 轮询会继续刷新状态
  }
}

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('mock.result.unsavedConfirm'),
      t('common.confirm'),
      {
        type: 'warning',
        confirmButtonText: t('mock.messages.leave'),
        cancelButtonText: t('mock.messages.stay')
      }
    )
    return true
  } catch {
    return false
  }
})

onMounted(load)
onUnmounted(clearPoll)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.mockResult')" :subtitle="t('mock.result.subtitle')">
      <template #actions>
        <el-button @click="router.push('/mock')">{{ t('mock.result.back') }}</el-button>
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

    <div v-else-if="loading && !detail" v-loading="loading" class="detail-loading" />

    <template v-else-if="detail">
      <el-alert
        v-if="!aiConfigured"
        type="warning"
        show-icon
        :closable="false"
      >
        <template #default>
          <span>{{ t('mock.result.aiUnavailable') }}</span>
          <el-button link type="primary" @click="router.push('/settings/ai')">
            {{ t('mock.prerequisites.goSettings') }}
          </el-button>
        </template>
      </el-alert>

      <el-alert
        v-if="answeredCount === 0"
        type="info"
        show-icon
        :closable="false"
      >
        {{ t('mock.result.zeroAnswerNotice') }}
      </el-alert>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('mock.result.summary') }}</h3>
            <el-tag type="info" effect="light">
              {{ t(`mock.sessionStatus.${detail.status}`) }}
            </el-tag>
          </div>
        </template>
        <el-descriptions :column="3" border>
          <el-descriptions-item :label="t('mock.result.startedAt')">
            {{ formatDateTime(detail.startedAt) }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('mock.result.endedAt')">
            {{ formatDateTime(detail.endedAt) }}
          </el-descriptions-item>
          <el-descriptions-item :label="t('mock.result.answeredCount')">
            {{ answeredCount }}
          </el-descriptions-item>
        </el-descriptions>
      </el-card>

      <el-alert
        v-if="isGenerating"
        type="info"
        show-icon
        :closable="false"
      >
        {{ t('mock.result.generatingHint') }}
      </el-alert>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('mock.result.qaTitle') }}</h3>
              <p class="section-sub">{{ t('mock.result.qaHint') }}</p>
            </div>
            <el-button
              type="primary"
              plain
              :loading="translating"
              :disabled="answeredCount === 0 || !aiConfigured || isGenerating"
              @click="translateAnswers"
            >
              {{ translating ? t('mock.result.translating') : t('mock.result.translate') }}
            </el-button>
          </div>
        </template>

        <el-empty v-if="qaPairs.length === 0" :description="t('mock.result.qaEmpty')" />

        <div v-else class="qa-list">
          <div v-for="(pair, index) in qaPairs" :key="pair.answer.id" class="qa-editor">
            <div class="reverse-editor-index">{{ index + 1 }}</div>
            <div class="qa-editor-fields">
              <div>
                <div class="qa-label">{{ t('mock.result.question') }}</div>
                <p class="qa-original">{{ pair.question.content }}</p>
              </div>
              <div>
                <div class="qa-label">{{ t('mock.result.answer') }}</div>
                <p class="qa-original">{{ pair.answer.content }}</p>
              </div>
              <div>
                <div class="qa-label">{{ t('mock.result.translation') }}</div>
                <el-input
                  v-model="translationDrafts[pair.answer.id]"
                  type="textarea"
                  :rows="3"
                  maxlength="20000"
                  :placeholder="t('mock.result.translationPlaceholder')"
                />
              </div>
            </div>
            <div class="qa-editor-actions">
              <el-button
                :loading="savingTranslationId === pair.answer.id"
                @click="saveTranslation(pair)"
              >
                {{ t('mock.result.saveTranslation') }}
              </el-button>
            </div>
          </div>
        </div>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('mock.result.feedbackTitle') }}</h3>
              <p class="section-sub">{{ t('mock.result.feedbackHint') }}</p>
            </div>
            <div class="mock-text-actions">
              <el-tag
                :type="feedbackStatus === 'generated' ? 'success'
                  : feedbackStatus === 'failed' ? 'danger' : 'info'"
                effect="light"
              >
                {{ t(`mock.generationStatus.${feedbackStatus}`) }}
              </el-tag>
              <el-button
                v-if="feedbackStatus === 'failed' && detail.feedbackTaskId"
                type="warning"
                plain
                :loading="retryingFeedback"
                @click="retryTask('feedback')"
              >
                {{ retryingFeedback ? t('mock.result.retrying') : t('mock.result.retry') }}
              </el-button>
            </div>
          </div>
        </template>
        <el-input
          v-model="feedbackText"
          type="textarea"
          :rows="8"
          maxlength="100000"
          show-word-limit
          :placeholder="t('mock.result.feedbackPlaceholder')"
          :disabled="feedbackStatus === 'generating'"
        />
        <div class="form-actions-bar">
          <el-button
            type="primary"
            :loading="savingFeedback"
            :disabled="!detail.feedback || feedbackStatus === 'generating'"
            @click="saveFeedback"
          >
            {{ savingFeedback ? t('mock.result.saving') : t('mock.result.save') }}
          </el-button>
        </div>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('mock.result.reportTitle') }}</h3>
              <p class="section-sub">{{ t('mock.result.reportHint') }}</p>
            </div>
            <div class="mock-text-actions">
              <el-tag
                :type="reportStatus === 'generated' ? 'success'
                  : reportStatus === 'failed' ? 'danger' : 'info'"
                effect="light"
              >
                {{ t(`mock.generationStatus.${reportStatus}`) }}
              </el-tag>
              <el-button
                v-if="reportStatus === 'failed' && detail.reportTaskId"
                type="warning"
                plain
                :loading="retryingReport"
                @click="retryTask('report')"
              >
                {{ retryingReport ? t('mock.result.retrying') : t('mock.result.retry') }}
              </el-button>
            </div>
          </div>
        </template>
        <el-input
          v-model="reportText"
          type="textarea"
          :rows="8"
          maxlength="100000"
          show-word-limit
          :placeholder="t('mock.result.reportPlaceholder')"
          :disabled="reportStatus === 'generating'"
        />
        <div class="form-actions-bar">
          <el-button
            type="primary"
            :loading="savingReport"
            :disabled="!detail.report || reportStatus === 'generating'"
            @click="saveReport"
          >
            {{ savingReport ? t('mock.result.saving') : t('mock.result.save') }}
          </el-button>
        </div>
      </el-card>
    </template>
  </section>
</template>

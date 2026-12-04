<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import MathText from '@/components/common/MathText.vue'
import QuestionPassageBlock from '@/components/common/QuestionPassageBlock.vue'
import QuestionRichText from '@/components/common/QuestionRichText.vue'
import { aiApi } from '@/api/ai'
import { bankApi } from '@/api/bank'
import type { AiConfig } from '@/types/ai'
import {
  isExamCode,
  isVisibleExamCode,
  type CheckResult,
  type ExamCode,
  type PracticeMode,
  type PracticeQuestion
} from '@/types/bank'
import { errorMessage } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const examCode = computed<ExamCode | null>(() => {
  const value = String(route.query.exam ?? '')
  return isExamCode(value) && isVisibleExamCode(value) ? value : null
})
const mode = computed(() => {
  const value = String(route.query.mode ?? '')
  return ['random', 'category', 'wrong'].includes(value) ? (value as PracticeMode) : null
})
const category = computed(() => {
  const value = route.query.category
  return typeof value === 'string' && value.trim() ? value.trim() : undefined
})
const limit = computed(() => {
  const parsed = Number(route.query.limit ?? 500)
  if (!Number.isFinite(parsed)) {
    return 500
  }
  return Math.min(500, Math.max(1, Math.trunc(parsed)))
})

const loading = ref(true)
const loadError = ref('')
const sessionId = ref<number | null>(null)
const questions = ref<PracticeQuestion[]>([])
const index = ref(0)
const selected = ref('')
const submitted = ref(false)
const result = ref<CheckResult | null>(null)
const checking = ref(false)
const aiConfig = ref<AiConfig | null>(null)
const aiGenerating = ref(false)
const aiError = ref('')

const current = computed<PracticeQuestion | null>(() => questions.value[index.value] ?? null)
const total = computed(() => questions.value.length)
const aiConfigured = computed(() => aiConfig.value?.configured === true)
const options = computed(() => {
  if (!current.value) {
    return []
  }
  const values = current.value.options?.length
    ? current.value.options
    : [
        current.value.optionA,
        current.value.optionB,
        current.value.optionC,
        current.value.optionD
      ]
  return values
    .filter((text) => Boolean(text))
    .map((text, index) => ({
      key: String.fromCharCode(65 + index),
      text
    }))
})
const isLast = computed(() => index.value + 1 >= total.value)

async function load() {
  if (!examCode.value || !mode.value) {
    await router.replace('/bank')
    return
  }
  loading.value = true
  loadError.value = ''
  sessionId.value = null
  questions.value = []
  try {
    const [start, config] = await Promise.all([
      bankApi.startSession({
        examCode: examCode.value,
        mode: mode.value,
        category: mode.value === 'category' ? category.value : undefined,
        limit: limit.value
      }),
      aiApi.getConfig().catch(() => null)
    ])
    sessionId.value = start.sessionId
    questions.value = start.questions
    aiConfig.value = config
    index.value = 0
    resetQuestionState()
  } catch (error) {
    loadError.value = errorMessage(error, t('bank.practice.loadFailed'))
  } finally {
    loading.value = false
  }
}

function resetQuestionState() {
  selected.value = ''
  submitted.value = false
  result.value = null
  aiError.value = ''
}

async function submit() {
  if (!current.value || submitted.value) {
    return
  }
  if (!selected.value) {
    ElMessage.warning(t('bank.practice.selectRequired'))
    return
  }
  if (!sessionId.value) {
    ElMessage.error(t('bank.practice.loadFailed'))
    return
  }
  checking.value = true
  aiError.value = ''
  try {
    result.value = await bankApi.submitAnswer(
      sessionId.value,
      current.value.id,
      selected.value
    )
    submitted.value = true
  } catch (error) {
    ElMessage.error(errorMessage(error, t('bank.practice.loadFailed')))
  } finally {
    checking.value = false
  }
}

async function generateAiExplanation() {
  if (!current.value || !aiConfigured.value) {
    return
  }
  if (result.value?.aiExplanation) {
    try {
      await ElMessageBox.confirm(
        t('bank.practice.regenerateConfirm'),
        t('bank.practice.regenerateAi'),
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
  aiGenerating.value = true
  aiError.value = ''
  try {
    const detail = await bankApi.generateAiExplanation(current.value.id)
    if (result.value) {
      result.value = {
        ...result.value,
        explanation: detail.explanation,
        aiExplanation: detail.aiExplanation
      }
    }
  } catch (error) {
    aiError.value = errorMessage(error, t('bank.practice.aiFailed'))
  } finally {
    aiGenerating.value = false
  }
}

async function nextQuestion() {
  if (isLast.value) {
    await finish()
    return
  }
  index.value++
  resetQuestionState()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function finish() {
  if (sessionId.value) {
    try {
      await bankApi.endSession(sessionId.value)
      sessionId.value = null
    } catch (error) {
      ElMessage.warning(errorMessage(error, t('bank.practice.endFailed')))
    }
  }
  if (mode.value === 'wrong' && examCode.value) {
    router.push({ path: '/bank/wrong', query: { exam: examCode.value } })
  } else {
    router.push('/bank')
  }
}

async function endPractice() {
  try {
    await ElMessageBox.confirm(
      t('bank.practice.endConfirm'),
      t('bank.practice.end'),
      {
        type: 'warning',
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  await finish()
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader
      :title="t('bank.practice.title')"
      :subtitle="examCode
        ? `${t(`bank.exam.${examCode}`)} · ${t('bank.practice.progress', {
          current: total === 0 ? 0 : index + 1,
          total
        })}`
        : ''"
    >
      <template #actions>
        <el-button @click="endPractice">{{ t('bank.practice.end') }}</el-button>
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

    <div v-else-if="loading" v-loading="loading" class="detail-loading" />

    <el-card v-else-if="!current" shadow="never" class="page-card">
      <el-empty :description="t('bank.practice.empty')">
        <p class="muted">{{ t('bank.practice.emptyHint') }}</p>
        <el-button type="primary" @click="router.push('/bank')">
          {{ t('bank.backHome') }}
        </el-button>
      </el-empty>
    </el-card>

    <el-card v-else shadow="never" class="page-card practice-card">
      <div class="practice-meta">
        <el-tag v-if="current.category" effect="light">{{ current.category }}</el-tag>
        <span class="muted">{{ t('bank.practice.progress', {
          current: index + 1,
          total
        }) }}</span>
      </div>

      <QuestionPassageBlock v-if="current.passage" :passage="current.passage" />

      <div class="practice-question">
        <QuestionRichText
          :text="current.questionText"
          :image-urls="current.imageUrls"
        />
      </div>

      <el-radio-group v-model="selected" :disabled="submitted" class="practice-options">
        <el-radio
          v-for="option in options"
          :key="option.key"
          :value="option.key"
          border
          class="practice-option"
        >
          <span class="practice-option-key">{{ option.key }}.</span>
          <span class="practice-option-text">
            <QuestionRichText :text="option.text" :image-urls="current.imageUrls" />
          </span>
        </el-radio>
      </el-radio-group>

      <div class="form-actions-bar">
        <el-button
          type="primary"
          :loading="checking"
          :disabled="submitted || !selected"
          @click="submit"
        >
          {{ checking ? t('bank.practice.checking') : t('bank.practice.submit') }}
        </el-button>
      </div>

      <div v-if="submitted && result" class="practice-result">
        <el-alert
          :type="result.correct ? 'success' : 'error'"
          :closable="false"
          show-icon
          :title="result.correct ? t('bank.practice.correct') : t('bank.practice.incorrect')"
        />
        <p class="practice-correct-answer">
          {{ t('bank.practice.correctAnswer', { answer: result.correctAnswer }) }}
        </p>

        <div v-if="result.aiExplanation" class="explanation-block">
          <div class="qa-label">
            {{ t('bank.practice.aiExplanation') }}
            <el-tag size="small" type="success" effect="light">AI</el-tag>
          </div>
          <p class="qa-original">
            <MathText :text="result.aiExplanation" />
          </p>
        </div>
        <div v-if="result.explanation" class="explanation-block">
          <div class="qa-label">{{ t('bank.practice.explanation') }}</div>
          <p class="qa-original">
            <MathText :text="result.explanation" />
          </p>
        </div>
        <p v-if="!result.aiExplanation && !result.explanation" class="hint">
          {{ t('bank.practice.noExplanation') }}
        </p>

        <div class="practice-ai-row">
          <el-button
            v-if="aiConfigured && (!result.explanation || result.aiExplanation)"
            :loading="aiGenerating"
            @click="generateAiExplanation"
          >
            {{ aiGenerating
              ? t('bank.practice.generatingAi')
              : result.aiExplanation
                ? t('bank.practice.regenerateAi')
                : t('bank.practice.generateAi') }}
          </el-button>
          <span v-else class="hint">{{ t('bank.practice.aiUnavailable') }}</span>
        </div>

        <el-alert
          v-if="aiError"
          :title="aiError"
          type="error"
          show-icon
          :closable="false"
        />

        <div class="form-actions-bar">
          <el-button type="primary" @click="nextQuestion">
            {{ isLast ? t('bank.practice.finish') : t('bank.practice.next') }}
          </el-button>
        </div>
      </div>
    </el-card>
  </section>
</template>

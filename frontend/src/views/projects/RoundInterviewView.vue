<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import RoundDetailHeader from '@/components/domain/RoundDetailHeader.vue'
import { aiApi } from '@/api/ai'
import { interviewApi } from '@/api/interview'
import { projectApi } from '@/api/projects'
import type { AiConfig } from '@/types/ai'
import type { QaItem, RoundReview } from '@/types/interview'
import type { Project, Round } from '@/types/project'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'

interface QaRow {
  id: number
  questionText: string
  answerText: string
  sortOrder: number
  baselineQuestion: string
  baselineAnswer: string
  translation: QaItem['translation']
  jpQuestionText: string
  jpAnswerText: string
  baselineJpQuestion: string
  baselineJpAnswer: string
}

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const projectId = computed(() => Number(route.params.id))
const roundId = computed(() => Number(route.params.roundId))

const loading = ref(true)
const loadError = ref('')
const project = ref<Project | null>(null)
const round = ref<Round | null>(null)
const aiConfig = ref<AiConfig | null>(null)

const qaRows = ref<QaRow[]>([])
const newQuestion = ref('')
const newAnswer = ref('')
const adding = ref(false)
const savingRowId = ref<number | null>(null)
const savingTranslationId = ref<number | null>(null)

const review = ref<RoundReview | null>(null)
const reviewContent = ref('')
const reviewBaseline = ref('')
const generatingReview = ref(false)
const savingReview = ref(false)
const translating = ref(false)

const aiConfigured = computed(() => aiConfig.value?.configured === true)
const qaDirty = computed(
  () =>
    qaRows.value.some(
      (row) =>
        row.questionText !== row.baselineQuestion || row.answerText !== row.baselineAnswer
    ) || Boolean(newQuestion.value.trim() || newAnswer.value.trim())
)
const translationDirty = computed(() =>
  qaRows.value.some(
    (row) =>
      row.jpQuestionText !== row.baselineJpQuestion
      || row.jpAnswerText !== row.baselineJpAnswer
  )
)
const reviewDirty = computed(
  () => Boolean(review.value) && reviewContent.value !== reviewBaseline.value
)
const isDirty = computed(() => qaDirty.value || translationDirty.value || reviewDirty.value)

const hasTranslations = computed(() =>
  qaRows.value.some((row) => row.translation !== null)
)
const canTranslate = computed(
  () => qaRows.value.length > 0 && aiConfigured.value && !qaDirty.value
)
const canGenerateReview = computed(
  () => qaRows.value.length > 0 && aiConfigured.value && !qaDirty.value
)

function toRow(item: QaItem): QaRow {
  return {
    id: item.id,
    questionText: item.questionText,
    answerText: item.answerText,
    sortOrder: item.sortOrder,
    baselineQuestion: item.questionText,
    baselineAnswer: item.answerText,
    translation: item.translation,
    jpQuestionText: item.translation?.jpQuestionText ?? '',
    jpAnswerText: item.translation?.jpAnswerText ?? '',
    baselineJpQuestion: item.translation?.jpQuestionText ?? '',
    baselineJpAnswer: item.translation?.jpAnswerText ?? ''
  }
}

function applyQa(items: QaItem[]) {
  qaRows.value = items.map(toRow)
}

function applyQaFields(row: QaRow, item: QaItem) {
  row.questionText = item.questionText
  row.answerText = item.answerText
  row.sortOrder = item.sortOrder
  row.baselineQuestion = item.questionText
  row.baselineAnswer = item.answerText
}

function applyTranslationFields(row: QaRow, item: QaItem) {
  row.translation = item.translation
  row.jpQuestionText = item.translation?.jpQuestionText ?? ''
  row.jpAnswerText = item.translation?.jpAnswerText ?? ''
  row.baselineJpQuestion = row.jpQuestionText
  row.baselineJpAnswer = row.jpAnswerText
}

function applyReview(data: RoundReview | null) {
  review.value = data
  reviewContent.value = data?.content ?? ''
  reviewBaseline.value = reviewContent.value
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, roundData, qaItems, reviewData, config] = await Promise.all([
      projectApi.get(projectId.value),
      projectApi.getRound(projectId.value, roundId.value),
      interviewApi.listQa(projectId.value, roundId.value),
      interviewApi.getReview(projectId.value, roundId.value),
      aiApi.getConfig().catch(() => null)
    ])
    project.value = projectData
    round.value = roundData
    aiConfig.value = config
    applyQa(qaItems)
    applyReview(reviewData)
    newQuestion.value = ''
    newAnswer.value = ''
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    round.value = null
  } finally {
    loading.value = false
  }
}

async function reloadQa() {
  applyQa(await interviewApi.listQa(projectId.value, roundId.value))
}

async function addQa() {
  if (!newQuestion.value.trim() || !newAnswer.value.trim()) {
    ElMessage.warning(t('projects.interview.qaRequired'))
    return
  }
  adding.value = true
  try {
    const created = await interviewApi.createQa(projectId.value, roundId.value, {
      questionText: newQuestion.value.trim(),
      answerText: newAnswer.value.trim()
    })
    qaRows.value.push(toRow(created))
    newQuestion.value = ''
    newAnswer.value = ''
    ElMessage.success(t('projects.interview.qaAdded'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    adding.value = false
  }
}

async function saveRow(row: QaRow) {
  if (!row.questionText.trim() || !row.answerText.trim()) {
    ElMessage.warning(t('projects.interview.qaRequired'))
    return
  }
  savingRowId.value = row.id
  try {
    const updated = await interviewApi.updateQa(projectId.value, roundId.value, row.id, {
      questionText: row.questionText.trim(),
      answerText: row.answerText.trim(),
      sortOrder: row.sortOrder
    })
    applyQaFields(row, updated)
    ElMessage.success(t('projects.interview.qaSaved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    savingRowId.value = null
  }
}

async function deleteRow(row: QaRow) {
  try {
    await ElMessageBox.confirm(
      t('projects.interview.deleteQaConfirm'),
      t('projects.interview.deleteQaTitle'),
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
    await interviewApi.deleteQa(projectId.value, roundId.value, row.id)
    qaRows.value = qaRows.value.filter((item) => item.id !== row.id)
    ElMessage.success(t('projects.interview.qaDeleted'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  }
}

async function generateReview() {
  if (!canGenerateReview.value) {
    return
  }
  if (review.value) {
    try {
      await ElMessageBox.confirm(
        t('projects.interview.generateReviewConfirm'),
        t('projects.interview.regenerateReview'),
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
  generatingReview.value = true
  try {
    const generated = await interviewApi.generateReview(projectId.value, roundId.value)
    applyReview(generated)
    ElMessage.success(t('projects.interview.reviewGenerateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.interview.generateFailed')))
  } finally {
    generatingReview.value = false
  }
}

async function saveReview() {
  if (!review.value || !reviewContent.value.trim()) {
    ElMessage.warning(t('projects.interview.reviewRequired'))
    return
  }
  savingReview.value = true
  try {
    const saved = await interviewApi.updateReview(
      projectId.value,
      roundId.value,
      reviewContent.value
    )
    applyReview(saved)
    ElMessage.success(t('projects.interview.reviewSaved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    savingReview.value = false
  }
}

async function translateRound() {
  if (!canTranslate.value) {
    return
  }
  if (hasTranslations.value) {
    try {
      await ElMessageBox.confirm(
        t('projects.interview.retranslateConfirm'),
        t('projects.interview.translate'),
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
    applyQa(await interviewApi.translateRound(projectId.value, roundId.value))
    ElMessage.success(t('projects.interview.translationGenerated'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.interview.translateFailed')))
  } finally {
    translating.value = false
  }
}

async function saveTranslation(row: QaRow) {
  if (!row.jpQuestionText.trim() || !row.jpAnswerText.trim()) {
    ElMessage.warning(t('projects.interview.translationRequired'))
    return
  }
  savingTranslationId.value = row.id
  try {
    const saved = await interviewApi.updateTranslation(
      projectId.value,
      roundId.value,
      row.id,
      {
        jpQuestionText: row.jpQuestionText.trim(),
        jpAnswerText: row.jpAnswerText.trim()
      }
    )
    applyTranslationFields(row, saved)
    ElMessage.success(t('projects.interview.translationSaved'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    savingTranslationId.value = null
  }
}

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('projects.interview.unsavedConfirm'),
      t('projects.form.save'),
      {
        confirmButtonText: t('projects.messages.leave'),
        cancelButtonText: t('projects.messages.stay'),
        type: 'warning'
      }
    )
    return true
  } catch {
    return false
  }
})

watch([projectId, roundId], load)
onMounted(load)
</script>

<template>
  <section class="page">
    <el-result v-if="loadError && !loading" icon="error" :title="loadError">
      <template #extra>
        <el-button type="primary" @click="load">{{ t('common.retry') }}</el-button>
        <el-button @click="router.push('/projects')">
          {{ t('projects.detail.back') }}
        </el-button>
      </template>
    </el-result>

    <div v-else-if="loading && !round" v-loading="loading" class="detail-loading" />

    <template v-else-if="project && round">
      <RoundDetailHeader :project="project" :round="round" active-tab="interview" />

      <el-alert
        v-if="!aiConfigured"
        type="warning"
        show-icon
        :closable="false"
        class="mb-16"
      >
        <template #default>
          <span>{{ t('projects.interview.aiUnavailable') }}</span>
          <el-button link type="primary" @click="router.push('/settings/ai')">
            {{ t('projects.reverse.goSettings') }}
          </el-button>
        </template>
      </el-alert>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.interview.qaTitle') }}</h3>
              <p class="section-sub">{{ t('projects.interview.qaHint', { n: qaRows.length }) }}</p>
            </div>
          </div>
        </template>

        <div v-if="qaRows.length" class="qa-list">
          <div v-for="(row, index) in qaRows" :key="row.id" class="qa-editor">
            <div class="reverse-editor-index">{{ index + 1 }}</div>
            <div class="qa-editor-fields">
              <label class="qa-label">{{ t('projects.interview.question') }}</label>
              <el-input
                v-model="row.questionText"
                type="textarea"
                :rows="2"
                maxlength="20000"
                :placeholder="t('projects.interview.questionPlaceholder')"
              />
              <label class="qa-label">{{ t('projects.interview.answer') }}</label>
              <el-input
                v-model="row.answerText"
                type="textarea"
                :rows="3"
                maxlength="20000"
                :placeholder="t('projects.interview.answerPlaceholder')"
              />
            </div>
            <div class="qa-editor-actions">
              <el-button
                type="primary"
                plain
                size="small"
                :loading="savingRowId === row.id"
                @click="saveRow(row)"
              >
                {{ t('projects.interview.saveQa') }}
              </el-button>
              <el-button type="danger" link size="small" @click="deleteRow(row)">
                {{ t('projects.interview.deleteQa') }}
              </el-button>
            </div>
          </div>
        </div>
        <el-empty v-else :description="t('projects.interview.emptyQa')">
          <p class="muted">{{ t('projects.interview.emptyQaHint') }}</p>
        </el-empty>

        <div class="qa-new">
          <h4>{{ t('projects.interview.addQa') }}</h4>
          <el-input
            v-model="newQuestion"
            type="textarea"
            :rows="2"
            maxlength="20000"
            :placeholder="t('projects.interview.questionPlaceholder')"
          />
          <el-input
            v-model="newAnswer"
            type="textarea"
            :rows="3"
            maxlength="20000"
            :placeholder="t('projects.interview.answerPlaceholder')"
          />
          <el-button type="primary" :loading="adding" @click="addQa">
            {{ t('projects.interview.addQa') }}
          </el-button>
        </div>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.interview.reviewTitle') }}</h3>
              <p v-if="review" class="section-sub">
                {{ t('projects.interview.generatedAt', { time: formatDateTime(review.generatedAt) }) }}
              </p>
            </div>
            <el-tag :type="review ? 'success' : 'info'" effect="light">
              {{ review ? t('projects.interview.reviewGenerated') : t('projects.interview.reviewNotGenerated') }}
            </el-tag>
          </div>
        </template>
        <p class="muted">{{ t('projects.interview.reviewHint') }}</p>
        <el-input
          v-model="reviewContent"
          type="textarea"
          :rows="10"
          maxlength="100000"
          :placeholder="t('projects.interview.reviewPlaceholder')"
        />
        <div class="form-actions-bar">
          <el-button
            type="primary"
            :loading="generatingReview"
            :disabled="!canGenerateReview"
            @click="generateReview"
          >
            {{
              generatingReview
                ? t('projects.interview.generating')
                : review
                  ? t('projects.interview.regenerateReview')
                  : t('projects.interview.generateReview')
            }}
          </el-button>
          <el-button :disabled="!review" :loading="savingReview" @click="saveReview">
            {{ t('projects.interview.saveReview') }}
          </el-button>
        </div>
        <p v-if="!qaRows.length" class="hint">{{ t('projects.interview.qaRequiredForReview') }}</p>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.interview.translationTitle') }}</h3>
              <p class="section-sub">{{ t('projects.interview.translationHint') }}</p>
            </div>
            <el-button
              type="primary"
              :loading="translating"
              :disabled="!canTranslate"
              @click="translateRound"
            >
              {{
                translating
                  ? t('projects.interview.translating')
                  : hasTranslations
                    ? t('projects.interview.retranslate')
                    : t('projects.interview.translate')
              }}
            </el-button>
          </div>
        </template>

        <div v-if="hasTranslations" class="translation-list">
          <div v-for="(row, index) in qaRows.filter((item) => item.translation)" :key="row.id" class="translation-editor">
            <div class="reverse-editor-index">{{ index + 1 }}</div>
            <div class="qa-editor-fields">
              <p class="muted small qa-original">{{ row.questionText }}</p>
              <label class="qa-label">{{ t('projects.interview.jpQuestion') }}</label>
              <el-input
                v-model="row.jpQuestionText"
                type="textarea"
                :rows="2"
                maxlength="20000"
              />
              <label class="qa-label">{{ t('projects.interview.jpAnswer') }}</label>
              <el-input
                v-model="row.jpAnswerText"
                type="textarea"
                :rows="3"
                maxlength="20000"
              />
            </div>
            <div class="qa-editor-actions">
              <el-button
                type="primary"
                plain
                size="small"
                :loading="savingTranslationId === row.id"
                @click="saveTranslation(row)"
              >
                {{ t('projects.interview.saveTranslation') }}
              </el-button>
            </div>
          </div>
        </div>
        <el-empty v-else :description="t('projects.interview.translationEmpty')" />

        <p v-if="qaDirty" class="hint">{{ t('projects.interview.saveQaFirst') }}</p>
      </el-card>
    </template>
  </section>
</template>

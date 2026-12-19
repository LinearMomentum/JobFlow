<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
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
const qaItems = ref<QaItem[]>([])

const review = ref<RoundReview | null>(null)
const reviewContent = ref('')
const reviewBaseline = ref('')
const editing = ref(false)
const generatingReview = ref(false)
const savingReview = ref(false)

const aiConfigured = computed(() => aiConfig.value?.configured === true)
const qaCount = computed(() => qaItems.value.length)
const canGenerateReview = computed(() => qaCount.value > 0 && aiConfigured.value)
const translationText = computed(() =>
  qaItems.value
    .map((item, index) =>
      item.translation
        ? `Q${index + 1}\n質問：${item.translation.jpQuestionText}\n回答：${item.translation.jpAnswerText}`
        : ''
    )
    .filter(Boolean)
    .join('\n\n')
)
const hasTranslations = computed(() => translationText.value.length > 0)
const reviewDirty = computed(
  () => editing.value && reviewContent.value !== reviewBaseline.value
)

function applyReview(data: RoundReview | null) {
  review.value = data
  reviewContent.value = data?.content ?? ''
  reviewBaseline.value = reviewContent.value
  editing.value = false
}

// A route can be reused, even for A -> B -> A while requests are in flight.
let revision = 0

async function load() {
  const current = ++revision
  generatingReview.value = false
  savingReview.value = false
  applyReview(null)
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, roundData, reviewData, qaList, config] = await Promise.all([
      projectApi.get(projectId.value),
      projectApi.getRound(projectId.value, roundId.value),
      interviewApi.getReview(projectId.value, roundId.value),
      interviewApi.listQa(projectId.value, roundId.value),
      aiApi.getConfig().catch(() => null)
    ])
    if (current !== revision) return
    project.value = projectData
    round.value = roundData
    aiConfig.value = config
    qaItems.value = qaList
    applyReview(reviewData)
  } catch (error) {
    if (current !== revision) return
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    round.value = null
  } finally {
    if (current === revision) loading.value = false
  }
}

function startEdit() {
  if (!review.value) {
    return
  }
  reviewContent.value = review.value.content
  reviewBaseline.value = review.value.content
  editing.value = true
}

function cancelEdit() {
  reviewContent.value = reviewBaseline.value
  editing.value = false
}

async function generateReview() {
  const current = revision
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
  if (current !== revision) return
  generatingReview.value = true
  try {
    const generated = await interviewApi.generateReview(projectId.value, roundId.value)
    if (current !== revision) return
    applyReview(generated)
    ElMessage.success(t('projects.interview.reviewGenerateSuccess'))
  } catch (error) {
    if (current !== revision) return
    ElMessage.error(errorMessage(error, t('projects.interview.generateFailed')))
  } finally {
    if (current === revision) generatingReview.value = false
  }
}

async function saveReview() {
  if (!review.value || !reviewContent.value.trim()) {
    ElMessage.warning(t('projects.interview.reviewRequired'))
    return
  }
  const current = revision
  savingReview.value = true
  try {
    const saved = await interviewApi.updateReview(
      projectId.value,
      roundId.value,
      reviewContent.value
    )
    if (current !== revision) return
    applyReview(saved)
    ElMessage.success(t('projects.interview.reviewSaved'))
  } catch (error) {
    if (current !== revision) return
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    if (current === revision) savingReview.value = false
  }
}

async function confirmDiscard() {
  if (!reviewDirty.value) {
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
}

onBeforeRouteLeave(confirmDiscard)
onBeforeRouteUpdate((to, from) => {
  if (to.params.id !== from.params.id || to.params.roundId !== from.params.roundId) {
    return confirmDiscard()
  }
})
watch([projectId, roundId], load, { immediate: true })
onUnmounted(() => { revision++ })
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

    <div v-else-if="loading" v-loading="loading" class="detail-loading" />

    <template v-else-if="project && round">
      <RoundDetailHeader :project="project" :round="round" active-tab="review" />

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
              <h3>{{ t('projects.interview.reviewTitle') }}</h3>
              <p v-if="review" class="section-sub">
                {{ t('projects.interview.generatedAt', { time: formatDateTime(review.generatedAt) }) }}
              </p>
            </div>
            <div class="section-actions">
              <el-tag :type="review ? 'success' : 'info'" effect="light">
                {{
                  review
                    ? t('projects.interview.reviewGenerated')
                    : t('projects.interview.reviewNotGenerated')
                }}
              </el-tag>
              <el-button
                v-if="review && !editing"
                link
                type="primary"
                :disabled="generatingReview"
                @click="startEdit"
              >
                {{ t('common.edit') }}
              </el-button>
            </div>
          </div>
        </template>

        <p class="muted">{{ t('projects.interview.reviewHint') }}</p>

        <template v-if="editing">
          <el-input
            v-model="reviewContent"
            type="textarea"
            :rows="16"
            :disabled="savingReview"
            maxlength="100000"
            :placeholder="t('projects.interview.reviewPlaceholder')"
          />
          <div class="form-actions-bar">
            <el-button type="primary" :loading="savingReview" @click="saveReview">
              {{ t('projects.interview.saveReview') }}
            </el-button>
            <el-button :disabled="savingReview" @click="cancelEdit">{{ t('common.cancel') }}</el-button>
          </div>
        </template>

        <template v-else-if="review">
          <article class="review-detail-content">{{ review.content }}</article>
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
                  : t('projects.interview.regenerateReview')
              }}
            </el-button>
          </div>
        </template>

        <el-empty v-else :description="t('projects.interview.reviewEmptyDetail')">
          <p class="muted">{{ t('projects.interview.reviewEmptyDetailHint') }}</p>
          <el-button
            type="primary"
            :loading="generatingReview"
            :disabled="!canGenerateReview"
            @click="generateReview"
          >
            {{ t('projects.interview.generateReview') }}
          </el-button>
        </el-empty>

        <p v-if="!qaCount" class="hint">
          {{ t('projects.interview.qaRequiredForReview') }}
        </p>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.interview.translationTitle') }}</h3>
              <p class="section-sub">
                {{ t('projects.interview.translationDetailHint') }}
              </p>
            </div>
            <el-tag :type="hasTranslations ? 'success' : 'info'" effect="light">
              {{
                hasTranslations
                  ? t('projects.interview.translationReady')
                  : t('projects.interview.translationEmpty')
              }}
            </el-tag>
          </div>
        </template>

        <div v-if="hasTranslations" class="review-detail-content">
          {{ translationText }}
        </div>
        <el-empty v-else :description="t('projects.interview.translationEmpty')">
          <p class="muted">
            {{ t('projects.interview.translationDetailEmptyHint') }}
          </p>
        </el-empty>
      </el-card>
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import RoundDetailHeader from '@/components/domain/RoundDetailHeader.vue'
import { aiApi } from '@/api/ai'
import { projectApi } from '@/api/projects'
import { reverseApi } from '@/api/reverse'
import type { AiConfig } from '@/types/ai'
import type { Project, Round } from '@/types/project'
import type { ReverseQuestion, ReverseQuestionList } from '@/types/reverse'
import { formatInterview } from '@/utils/date'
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
const reverseData = ref<ReverseQuestionList | null>(null)
const aiConfig = ref<AiConfig | null>(null)
const history = ref<Array<{ round: Round; items: ReverseQuestion[] }>>([])

const draft = ref<Array<{ content: string; note: string }>>([])
const baseline = ref('')

const saving = ref(false)
const generating = ref(false)
const rewriting = ref(false)

const candidateDialogVisible = ref(false)
const candidates = ref<string[]>([])
const selectedCandidates = ref<Array<string | number>>([])

const aiConfigured = computed(() => aiConfig.value?.configured === true)
const canGenerate = computed(
  () => Boolean(reverseData.value?.canGenerate) && aiConfigured.value
)
const canRewrite = computed(
  () => Boolean(reverseData.value?.canRewrite) && aiConfigured.value
)

const generateReason = computed(() => {
  if (!aiConfigured.value) {
    return 'AI_NOT_CONFIGURED'
  }
  return reverseData.value?.generateBlockedReason ?? null
})

const rewriteReason = computed(() => {
  if (!aiConfigured.value) {
    return 'AI_NOT_CONFIGURED'
  }
  return reverseData.value?.rewriteBlockedReason ?? null
})

const previousRoundName = computed(() => {
  const previousId = reverseData.value?.previousRoundId
  if (!previousId) {
    return ''
  }
  return history.value.find((item) => item.round.id === previousId)?.round.name ?? ''
})

const isDirty = computed(() => JSON.stringify(draft.value) !== baseline.value)

function snapshot() {
  return JSON.stringify(draft.value)
}

function fillDraft(items: Array<{ content: string; note?: string | null }>) {
  draft.value = items.map((item) => ({
    content: item.content,
    note: item.note ?? ''
  }))
}

function resetBaseline() {
  baseline.value = snapshot()
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, roundData, listData, rounds, config] = await Promise.all([
      projectApi.get(projectId.value),
      projectApi.getRound(projectId.value, roundId.value),
      reverseApi.get(projectId.value, roundId.value),
      projectApi.rounds(projectId.value),
      aiApi.getConfig().catch(() => null)
    ])
    project.value = projectData
    round.value = roundData
    reverseData.value = listData
    aiConfig.value = config
    fillDraft(listData.items)
    resetBaseline()

    const previousRounds = rounds
      .filter((item) => item.roundNo < roundData.roundNo)
      .sort((left, right) => left.roundNo - right.roundNo)
    history.value = await Promise.all(
      previousRounds.map(async (previous) => {
        try {
          const previousData = await reverseApi.get(projectId.value, previous.id)
          return { round: previous, items: previousData.items }
        } catch {
          return { round: previous, items: [] }
        }
      })
    )
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    round.value = null
  } finally {
    loading.value = false
  }
}

function addItem() {
  draft.value.push({ content: '', note: '' })
}

function removeItem(index: number) {
  draft.value.splice(index, 1)
}

function moveUp(index: number) {
  if (index === 0) {
    return
  }
  const [item] = draft.value.splice(index, 1)
  draft.value.splice(index - 1, 0, item)
}

function moveDown(index: number) {
  if (index >= draft.value.length - 1) {
    return
  }
  const [item] = draft.value.splice(index, 1)
  draft.value.splice(index + 1, 0, item)
}

async function save() {
  if (draft.value.some((item) => !item.content.trim())) {
    ElMessage.warning(t('projects.reverse.contentRequired'))
    return
  }
  saving.value = true
  try {
    const saved = await reverseApi.save(
      projectId.value,
      roundId.value,
      draft.value.map((item, index) => ({
        content: item.content.trim(),
        note: item.note.trim() || null,
        sortOrder: index
      }))
    )
    fillDraft(saved)
    resetBaseline()
    ElMessage.success(t('projects.reverse.saveSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    saving.value = false
  }
}

async function generateCandidates() {
  if (!canGenerate.value) {
    return
  }
  generating.value = true
  try {
    const result = await reverseApi.generateCandidates(projectId.value, roundId.value)
    candidates.value = result.candidates.map((item) => item.content)
    selectedCandidates.value = candidates.value.map((_, index) => index)
    candidateDialogVisible.value = true
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.reverse.generateFailed')))
  } finally {
    generating.value = false
  }
}

function addSelectedCandidates() {
  const selected = selectedCandidates.value
    .map((value) => {
      const index = typeof value === 'number' ? value : Number(value)
      return Number.isInteger(index) ? candidates.value[index] : undefined
    })
    .filter((value): value is string => Boolean(value))
  if (selected.length === 0) {
    ElMessage.warning(t('projects.reverse.selectAtLeastOne'))
    return
  }
  for (const content of selected) {
    draft.value.push({ content, note: '' })
  }
  candidateDialogVisible.value = false
  candidates.value = []
  selectedCandidates.value = []
  ElMessage.success(t('projects.reverse.addedToRound'))
}

async function rewrite() {
  if (!canRewrite.value) {
    return
  }
  if (draft.value.some((item) => item.content.trim())) {
    try {
      await ElMessageBox.confirm(
        t('projects.reverse.rewriteConfirm'),
        t('projects.reverse.rewrite'),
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
  rewriting.value = true
  try {
    const result = await reverseApi.rewrite(projectId.value, roundId.value)
    fillDraft(result.items.map((item) => ({ content: item.content, note: '' })))
    ElMessage.success(t('projects.reverse.rewriteSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.reverse.rewriteFailed')))
  } finally {
    rewriting.value = false
  }
}

function reasonText(reason: string | null) {
  return reason ? t(`projects.reverse.reasons.${reason}`) : ''
}

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('projects.reverse.unsavedConfirm'),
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

    <template v-else-if="project && round && reverseData">
      <RoundDetailHeader :project="project" :round="round" active-tab="reverse" />

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.reverse.currentTitle') }}</h3>
              <p class="section-sub">
                {{ t('projects.reverse.currentHint', { n: draft.length }) }}
              </p>
            </div>
            <el-button @click="addItem">{{ t('projects.reverse.addItem') }}</el-button>
          </div>
        </template>

        <div v-if="draft.length" class="reverse-editor-list">
          <div v-for="(item, index) in draft" :key="index" class="reverse-editor">
            <div class="reverse-editor-index">{{ index + 1 }}</div>
            <div class="reverse-editor-fields">
              <el-input
                v-model="item.content"
                type="textarea"
                :rows="2"
                maxlength="20000"
                :placeholder="t('projects.reverse.contentPlaceholder')"
              />
              <el-input
                v-model="item.note"
                type="textarea"
                :rows="1"
                maxlength="20000"
                :placeholder="t('projects.reverse.notePlaceholder')"
              />
            </div>
            <div class="reverse-editor-actions">
              <el-button link :disabled="index === 0" @click="moveUp(index)">↑</el-button>
              <el-button
                link
                :disabled="index === draft.length - 1"
                @click="moveDown(index)"
              >↓</el-button>
              <el-button link type="danger" @click="removeItem(index)">
                {{ t('projects.reverse.delete') }}
              </el-button>
            </div>
          </div>
        </div>
        <el-empty v-else :description="t('projects.reverse.empty')">
          <p class="muted">{{ t('projects.reverse.emptyHint') }}</p>
        </el-empty>

        <div class="form-actions-bar">
          <el-button type="primary" :loading="saving" @click="save">
            {{ t('projects.reverse.save') }}
          </el-button>
          <el-button @click="addItem">{{ t('projects.reverse.addItem') }}</el-button>
        </div>
      </el-card>

      <el-card v-if="round.roundNo === 1" shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.reverse.candidateTitle') }}</h3>
            <el-tag :type="canGenerate ? 'success' : 'info'" effect="light">
              {{ canGenerate ? t('projects.reverse.available') : t('projects.reverse.unavailable') }}
            </el-tag>
          </div>
        </template>
        <p class="muted">{{ t('projects.reverse.candidateHint') }}</p>
        <el-alert
          v-if="generateReason"
          type="warning"
          show-icon
          :closable="false"
          class="mb-16"
        >
          {{ reasonText(generateReason) }}
          <el-button
            v-if="generateReason === 'AI_NOT_CONFIGURED'"
            link
            type="primary"
            @click="router.push('/settings/ai')"
          >
            {{ t('projects.reverse.goSettings') }}
          </el-button>
        </el-alert>
        <el-button type="primary" :loading="generating" :disabled="!canGenerate" @click="generateCandidates">
          {{ generating ? t('projects.reverse.generating') : t('projects.reverse.generateCandidates') }}
        </el-button>
      </el-card>

      <el-card v-else shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.reverse.rewriteTitle') }}</h3>
            <el-tag :type="canRewrite ? 'success' : 'info'" effect="light">
              {{ canRewrite ? t('projects.reverse.available') : t('projects.reverse.unavailable') }}
            </el-tag>
          </div>
        </template>
        <p class="muted">
          {{ t('projects.reverse.previousRound') }}：{{ previousRoundName || '—' }}
          ·
          {{
            reverseData.previousReviewAvailable
              ? t('projects.reverse.previousReviewAvailable')
              : t('projects.reverse.previousReviewMissing')
          }}
        </p>
        <el-alert
          v-if="rewriteReason"
          type="warning"
          show-icon
          :closable="false"
          class="mb-16"
        >
          {{ reasonText(rewriteReason) }}
          <el-button
            v-if="rewriteReason === 'AI_NOT_CONFIGURED'"
            link
            type="primary"
            @click="router.push('/settings/ai')"
          >
            {{ t('projects.reverse.goSettings') }}
          </el-button>
        </el-alert>
        <el-button type="primary" :loading="rewriting" :disabled="!canRewrite" @click="rewrite">
          {{ rewriting ? t('projects.reverse.rewriting') : t('projects.reverse.rewrite') }}
        </el-button>
      </el-card>

      <el-card v-if="history.length" shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.reverse.historyTitle') }}</h3>
            <span class="muted small">{{ t('projects.reverse.readOnly') }}</span>
          </div>
        </template>
        <div v-for="entry in history" :key="entry.round.id" class="history-block">
          <strong>{{ entry.round.name }} · {{ formatInterview(entry.round.interviewDate, entry.round.interviewTime) }}</strong>
          <ul v-if="entry.items.length">
            <li v-for="item in entry.items" :key="item.id">{{ item.content }}</li>
          </ul>
          <p v-else class="muted small">{{ t('projects.reverse.historyEmpty') }}</p>
        </div>
      </el-card>
    </template>

    <el-dialog
      v-model="candidateDialogVisible"
      :title="t('projects.reverse.candidatesTitle')"
      width="720px"
    >
      <el-checkbox-group v-model="selectedCandidates" class="candidate-list">
        <el-checkbox
          v-for="(candidate, index) in candidates"
          :key="index"
          :value="index"
          class="candidate-item"
        >
          {{ candidate }}
        </el-checkbox>
      </el-checkbox-group>
      <template #footer>
        <el-button @click="candidateDialogVisible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button type="primary" @click="addSelectedCandidates">
          {{ t('projects.reverse.addSelected') }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

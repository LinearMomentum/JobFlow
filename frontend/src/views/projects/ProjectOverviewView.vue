<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import InterviewLink from '@/components/domain/InterviewLink.vue'
import RoundFormDialog from '@/components/domain/RoundFormDialog.vue'
import ProjectDetailHeader from '@/components/domain/ProjectDetailHeader.vue'
import { projectApi } from '@/api/projects'
import type { ProjectOverview } from '@/types/project'
import { formatInterview, formatDateTime } from '@/utils/date'
import { nextInterview } from '@/utils/interviewLink'
import { errorMessage } from '@/utils/error'
import { roundStatusTagType, type TagType } from '@/utils/project'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const projectId = computed(() => Number(route.params.id))

const loading = ref(true)
const loadError = ref('')
const overview = ref<ProjectOverview | null>(null)
const addRoundVisible = ref(false)

const upcoming = computed(() => nextInterview(overview.value?.rounds ?? []))

const nextRoundNo = computed(() => {
  for (let candidate = 1; candidate <= 3; candidate += 1) {
    if (!overview.value?.rounds.some((round) => round.roundNo === candidate)) {
      return candidate
    }
  }
  return (overview.value?.project.roundCount ?? 0) + 1
})

const selfIntroStatus = computed<{ text: string; type: TagType }>(() => {
  const intro = overview.value?.selfIntro
  if (!intro) {
    return { text: t('projects.selfIntroStatus.none'), type: 'info' }
  }
  if (intro.hasPending) {
    return { text: t('projects.selfIntroStatus.pending'), type: 'warning' }
  }
  if (intro.hasFinal) {
    return { text: t('projects.selfIntroStatus.final'), type: 'success' }
  }
  switch (intro.draftStatus) {
    case 'generating':
      return { text: t('projects.selfIntroStatus.generating'), type: 'info' }
    case 'not_generated':
      return { text: t('projects.selfIntroStatus.not_generated'), type: 'info' }
    case 'failed':
      return { text: t('projects.selfIntroStatus.failed'), type: 'danger' }
    case 'generated':
      return { text: t('projects.selfIntroStatus.pending'), type: 'warning' }
    default:
      return { text: t('projects.selfIntroStatus.none'), type: 'info' }
  }
})

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    overview.value = await projectApi.overview(projectId.value)
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    overview.value = null
  } finally {
    loading.value = false
  }
}

function openRound(roundId: number, tab: 'reverse' | 'interview') {
  router.push(`/projects/${projectId.value}/rounds/${roundId}/${tab}`)
}

watch(projectId, load)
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

    <div v-else-if="loading && !overview" v-loading="loading" class="detail-loading" />

    <template v-else-if="overview">
      <ProjectDetailHeader :project="overview.project" active-tab="overview" />

      <div class="grid-2">
        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="section-head">
              <h3>{{ t('projects.overview.companyTitle') }}</h3>
              <span class="muted small">{{ overview.project.companyNature || '—' }}</span>
            </div>
          </template>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item :label="t('projects.overview.companyName')">
              {{ overview.project.companyName }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.table.applicationPlatform')">
              {{ overview.project.applicationPlatform || '—' }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.rounds.nextLink')">
              <InterviewLink :url="upcoming?.interviewUrl" />
              <span v-if="upcoming?.interviewUrl" class="muted small">
                {{ formatInterview(upcoming.interviewDate, upcoming.interviewTime) }}
              </span>
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.overview.companyNature')">
              {{ overview.project.companyNature || '—' }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.overview.companyAddress')">
              {{ overview.project.companyAddress || '—' }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.overview.companyScope')">
              <div class="pre-wrap">{{ overview.project.companyScope || '—' }}</div>
            </el-descriptions-item>
          </el-descriptions>
        </el-card>

        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="section-head">
              <h3>
                {{
                  overview.project.projectType === 'case_interview'
                    ? t('projects.overview.caseTitle')
                    : t('projects.overview.positionTitle')
                }}
              </h3>
            </div>
          </template>
          <el-descriptions v-if="overview.project.projectType === 'company_interview'" :column="1" size="small" border>
            <el-descriptions-item :label="t('projects.overview.jobTitle')">
              {{ overview.project.jobTitle || '—' }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.overview.jobDescription')">
              <div class="pre-wrap">{{ overview.project.jobDescription || '—' }}</div>
            </el-descriptions-item>
          </el-descriptions>
          <el-descriptions v-else :column="1" size="small" border>
            <el-descriptions-item :label="t('projects.overview.caseName')">
              {{ overview.project.caseTitle || '—' }}
            </el-descriptions-item>
            <el-descriptions-item :label="t('projects.overview.caseDescription')">
              <div class="pre-wrap">{{ overview.project.caseDescription || '—' }}</div>
            </el-descriptions-item>
          </el-descriptions>
        </el-card>
      </div>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.overview.roundsTitle') }}</h3>
              <p class="section-sub">{{ t('projects.overview.roundsHint') }}</p>
            </div>
            <el-button
              v-if="overview.project.roundCount < 3"
              type="primary"
              plain
              @click="addRoundVisible = true"
            >
              {{ t('projects.overview.addRound') }}
            </el-button>
            <el-tag v-else type="info">{{ t('projects.rounds.limitReached') }}</el-tag>
          </div>
        </template>

        <el-table :data="overview.rounds" class="round-table">
          <el-table-column :label="t('projects.rounds.columns.round')" min-width="150">
            <template #default="{ row }">{{ row.name }}</template>
          </el-table-column>
          <el-table-column :label="t('projects.rounds.columns.date')" width="175">
            <template #default="{ row }">{{ formatInterview(row.interviewDate, row.interviewTime) }}</template>
          </el-table-column>
          <el-table-column :label="t('projects.rounds.columns.duration')" width="120">
            <template #default="{ row }">
              {{ t('projects.rounds.durationValue', { n: row.plannedDurationMinutes }) }}
            </template>
          </el-table-column>
          <el-table-column :label="t('projects.rounds.link')" width="140">
            <template #default="{ row }"><InterviewLink :url="row.interviewUrl" /></template>
          </el-table-column>
          <el-table-column :label="t('projects.rounds.columns.status')" width="110">
            <template #default="{ row }">
              <el-tag :type="roundStatusTagType(row.status)" effect="light">
                {{ t(`projects.roundStatus.${row.status}`) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column :label="t('projects.rounds.columns.actions')" width="200">
            <template #default="{ row }">
              <el-button link type="primary" @click="openRound(row.id, 'reverse')">
                {{ t('projects.overview.reverse') }}
              </el-button>
              <el-button link type="primary" @click="openRound(row.id, 'interview')">
                {{ t('projects.overview.interview') }}
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="t('projects.overview.noRounds')">
              <p class="muted">{{ t('projects.overview.noRoundsHint') }}</p>
              <el-button type="primary" @click="addRoundVisible = true">
                {{ t('projects.overview.addRound') }}
              </el-button>
            </el-empty>
          </template>
        </el-table>
      </el-card>

      <div class="grid-2">
        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="section-head">
              <h3>{{ t('projects.overview.selfIntroTitle') }}</h3>
              <el-tag :type="selfIntroStatus.type" effect="light">
                {{ selfIntroStatus.text }}
              </el-tag>
            </div>
          </template>
          <p class="muted">{{ t('projects.overview.selfIntroHint') }}</p>
          <el-button
            class="mt-12"
            @click="router.push(`/projects/${projectId}/self-intro`)"
          >
            {{ t('projects.overview.openSelfIntro') }}
          </el-button>
        </el-card>

        <el-card shadow="never" class="page-card">
          <template #header>
            <div class="section-head">
              <h3>{{ t('projects.overview.aiRecordsTitle') }}</h3>
              <el-tag type="info" effect="plain">
                {{ t('projects.overview.aiRecordsHint', { count: overview.aiRecord.count }) }}
              </el-tag>
            </div>
          </template>
          <p v-if="overview.aiRecord.lastUpdatedAt" class="muted">
            {{
              t('projects.overview.updatedAt', {
                time: formatDateTime(overview.aiRecord.lastUpdatedAt)
              })
            }}
          </p>
          <p v-else class="muted">{{ t('projects.overview.noAiRecords') }}</p>
          <el-button
            class="mt-12"
            @click="router.push(`/projects/${projectId}/ai-records`)"
          >
            {{ t('projects.overview.openAiRecords') }}
          </el-button>
        </el-card>
      </div>
    </template>

    <RoundFormDialog
      v-if="overview"
      v-model="addRoundVisible"
      :project-id="overview.project.id"
      :next-round-no="nextRoundNo"
      @saved="load"
    />
  </section>
</template>

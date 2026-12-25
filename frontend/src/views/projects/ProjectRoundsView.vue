<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import ProjectDetailHeader from '@/components/domain/ProjectDetailHeader.vue'
import InterviewLink from '@/components/domain/InterviewLink.vue'
import RoundFormDialog from '@/components/domain/RoundFormDialog.vue'
import { projectApi } from '@/api/projects'
import type { Project, Round } from '@/types/project'
import { formatInterview } from '@/utils/date'
import { errorMessage } from '@/utils/error'
import { roundStatusTagType } from '@/utils/project'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const projectId = computed(() => Number(route.params.id))

const loading = ref(true)
const loadError = ref('')
const project = ref<Project | null>(null)
const rounds = ref<Round[]>([])

const roundDialogVisible = ref(false)
const editingRound = ref<Round | null>(null)

const nextRoundNo = computed(() => {
  for (let candidate = 1; candidate <= 3; candidate += 1) {
    if (!rounds.value.some((round) => round.roundNo === candidate)) {
      return candidate
    }
  }
  return 3
})

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, roundData] = await Promise.all([
      projectApi.get(projectId.value),
      projectApi.rounds(projectId.value)
    ])
    project.value = projectData
    rounds.value = roundData
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    rounds.value = []
  } finally {
    loading.value = false
  }
}

function openAddRound() {
  editingRound.value = null
  roundDialogVisible.value = true
}

function openEditRound(round: any) {
  editingRound.value = round
  roundDialogVisible.value = true
}

function openRound(round: any, tab: 'reverse' | 'interview') {
  router.push(`/projects/${projectId.value}/rounds/${round.id}/${tab}`)
}

async function removeRound(round: any) {
  try {
    await ElMessageBox.confirm(
      t('projects.rounds.deleteConfirm', { name: round.name }),
      t('projects.rounds.deleteTitle'),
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
    await projectApi.deleteRound(projectId.value, round.id)
    ElMessage.success(t('projects.messages.roundDeleteSuccess'))
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  }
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

    <div v-else-if="loading && !project" v-loading="loading" class="detail-loading" />

    <template v-else-if="project">
      <ProjectDetailHeader :project="project" active-tab="rounds" />

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.rounds.title') }}</h3>
              <p class="section-sub">{{ t('projects.rounds.hint') }}</p>
            </div>
            <el-button
              v-if="project.roundCount < 3"
              type="primary"
              @click="openAddRound"
            >
              {{ t('projects.rounds.add') }}
            </el-button>
            <el-tag v-else type="info">{{ t('projects.rounds.limitReached') }}</el-tag>
          </div>
        </template>

        <el-table v-loading="loading" :data="rounds" class="round-table">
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
          <el-table-column :label="t('projects.rounds.columns.actions')" width="300">
            <template #default="{ row }">
              <el-button link type="primary" @click="openRound(row, 'reverse')">
                {{ t('projects.rounds.reverse') }}
              </el-button>
              <el-button link type="primary" @click="openRound(row, 'interview')">
                {{ t('projects.rounds.interview') }}
              </el-button>
              <el-button link @click="openEditRound(row)">
                {{ t('projects.rounds.edit') }}
              </el-button>
              <el-button link type="danger" @click="removeRound(row)">
                {{ t('projects.rounds.delete') }}
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="t('projects.overview.noRounds')">
              <p class="muted">{{ t('projects.overview.noRoundsHint') }}</p>
              <el-button type="primary" @click="openAddRound">
                {{ t('projects.rounds.add') }}
              </el-button>
            </el-empty>
          </template>
        </el-table>
      </el-card>
    </template>

    <RoundFormDialog
      v-if="project"
      v-model="roundDialogVisible"
      :project-id="project.id"
      :round="editingRound"
      :next-round-no="nextRoundNo"
      @saved="load"
    />
  </section>
</template>

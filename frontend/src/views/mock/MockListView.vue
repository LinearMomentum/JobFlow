<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { aiApi } from '@/api/ai'
import { mockApi } from '@/api/mock'
import { projectApi } from '@/api/projects'
import type { AiConfig } from '@/types/ai'
import type { MockSessionStatus, MockSessionSummary } from '@/types/mock'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'

const router = useRouter()
const { t } = useI18n()

const loading = ref(false)
const loadError = ref('')
const items = ref<MockSessionSummary[]>([])
const total = ref(0)
const aiConfig = ref<AiConfig | null>(null)
const reviewsAvailable = ref<boolean | null>(null)
const availabilityError = ref('')
const starting = ref(false)

const filters = reactive<{
  status: MockSessionStatus | ''
  page: number
  pageSize: number
}>({
  status: '',
  page: 1,
  pageSize: 20
})

const aiConfigured = computed(() => aiConfig.value?.configured === true)
const canStart = computed(
  () => reviewsAvailable.value === true && aiConfigured.value && !starting.value
)

async function loadList() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await mockApi.list({
      status: filters.status || undefined,
      page: filters.page,
      pageSize: filters.pageSize
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    loadError.value = errorMessage(error, t('mock.messages.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function loadAiConfig() {
  try {
    aiConfig.value = await aiApi.getConfig()
  } catch {
    aiConfig.value = null
  }
}

async function checkReviews() {
  reviewsAvailable.value = null
  availabilityError.value = ''
  try {
    reviewsAvailable.value = await hasAnySavedReview()
  } catch (error) {
    reviewsAvailable.value = false
    availabilityError.value = errorMessage(error, t('mock.prerequisites.checkFailed'))
  }
}

async function hasAnySavedReview(): Promise<boolean> {
  const pageSize = 100
  let page = 1
  while (true) {
    const projects = await projectApi.list({ page, pageSize })
    const roundLists = await Promise.all(
      projects.items
        .filter((project) => project.roundCount > 0)
        .map((project) => projectApi.rounds(project.id))
    )
    if (roundLists.some((rounds) => rounds.some((round) => round.status === 'reviewed'))) {
      return true
    }
    if (page * pageSize >= projects.total) {
      return false
    }
    page++
  }
}

async function load() {
  await Promise.all([loadList(), loadAiConfig(), checkReviews()])
}

function onStatusChange(value: unknown) {
  if (value === '' || value === 'in_progress' || value === 'ended') {
    filters.status = value
    filters.page = 1
    loadList()
  }
}

function onPageChange(page: number) {
  filters.page = page
  loadList()
}

async function startSession() {
  if (!canStart.value) {
    return
  }
  starting.value = true
  try {
    const session = await mockApi.create()
    await router.push(`/mock/${session.id}`)
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.messages.startFailed')))
    await checkReviews()
  } finally {
    starting.value = false
  }
}

function openSession(row: any) {
  router.push(row.status === 'in_progress' ? `/mock/${row.id}` : `/mock/${row.id}/result`)
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.mock')" :subtitle="t('mock.subtitle')">
      <template #actions>
        <el-button type="primary" :loading="starting" :disabled="!canStart" @click="startSession">
          {{ starting ? t('mock.starting') : t('mock.start') }}
        </el-button>
      </template>
    </PageHeader>

    <el-alert type="info" :closable="false" show-icon>
      <template #default>
        <div>{{ t('mock.intro') }}</div>
        <div class="small">{{ t('mock.contextHint') }}</div>
      </template>
    </el-alert>

    <el-alert
      v-if="reviewsAvailable === null && !availabilityError"
      type="info"
      :closable="false"
      show-icon
    >
      {{ t('mock.prerequisites.checking') }}
    </el-alert>

    <el-alert
      v-else-if="availabilityError"
      type="error"
      show-icon
      :closable="false"
    >
      <template #default>
        <span>{{ availabilityError }}</span>
        <el-button link type="primary" @click="checkReviews">{{ t('common.retry') }}</el-button>
      </template>
    </el-alert>

    <el-alert
      v-else-if="reviewsAvailable === false"
      type="warning"
      :closable="false"
      show-icon
    >
      <template #default>
        <span>{{ t('mock.prerequisites.noReviews') }}</span>
        <el-button link type="primary" @click="router.push('/projects')">
          {{ t('mock.prerequisites.goProjects') }}
        </el-button>
      </template>
    </el-alert>

    <el-alert
      v-if="!aiConfigured"
      type="warning"
      :closable="false"
      show-icon
    >
      <template #default>
        <span>{{ t('mock.prerequisites.noAi') }}</span>
        <el-button link type="primary" @click="router.push('/settings/ai')">
          {{ t('mock.prerequisites.goSettings') }}
        </el-button>
      </template>
    </el-alert>

    <el-card shadow="never" class="page-card">
      <div class="filter-bar">
        <el-select
          :model-value="filters.status"
          class="filter-type"
          @update:model-value="onStatusChange"
        >
          <el-option :label="t('mock.filter.all')" value="" />
          <el-option :label="t('mock.sessionStatus.in_progress')" value="in_progress" />
          <el-option :label="t('mock.sessionStatus.ended')" value="ended" />
        </el-select>
        <el-button :disabled="filters.status === ''" @click="onStatusChange('')">
          {{ t('mock.filter.clear') }}
        </el-button>
      </div>

      <el-alert
        v-if="loadError"
        :title="loadError"
        type="error"
        show-icon
        :closable="false"
        class="mb-16"
      >
        <template #default>
          <el-button size="small" @click="loadList">{{ t('common.retry') }}</el-button>
        </template>
      </el-alert>

      <el-table v-loading="loading" :data="items" class="project-table" @row-click="openSession">
        <el-table-column :label="t('mock.table.startedAt')" width="180">
          <template #default="{ row }">{{ formatDateTime(row.startedAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('mock.table.answeredCount')" width="110">
          <template #default="{ row }">{{ row.answeredCount }}</template>
        </el-table-column>
        <el-table-column :label="t('mock.table.status')" width="120">
          <template #default="{ row }">
            <el-tag
              :type="row.status === 'in_progress' ? 'warning' : 'info'"
              effect="light"
            >
              {{ t(`mock.sessionStatus.${row.status}`) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('mock.table.reportStatus')" width="140">
          <template #default="{ row }">
            <el-tag
              :type="row.reportStatus === 'generated' ? 'success'
                : row.reportStatus === 'failed' ? 'danger' : 'info'"
              effect="light"
            >
              {{ t(`mock.generationStatus.${row.reportStatus}`) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('mock.table.actions')" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openSession(row)">
              {{ row.status === 'in_progress' ? t('mock.table.continue') : t('mock.table.open') }}
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty
            :description="
              reviewsAvailable === false
                ? t('mock.prerequisites.noReviews')
                : t('mock.table.empty')
            "
          >
            <p class="muted">{{ t('mock.table.emptyHint') }}</p>
          </el-empty>
        </template>
      </el-table>

      <div v-if="total > 0" class="pagination-bar">
        <el-pagination
          :current-page="filters.page"
          :page-size="filters.pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="onPageChange"
        />
      </div>
    </el-card>
  </section>
</template>

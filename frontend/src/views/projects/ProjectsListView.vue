<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import PageHeader from '@/components/common/PageHeader.vue'
import { projectApi } from '@/api/projects'
import type { ProjectListItem, ProjectTypeFilter } from '@/types/project'
import { formatDate, formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'
import { projectTypeTagType } from '@/utils/project'

const router = useRouter()
const { t } = useI18n()

const loading = ref(false)
const loadError = ref('')
const items = ref<ProjectListItem[]>([])
const total = ref(0)

const filters = reactive<{
  keyword: string
  type: ProjectTypeFilter
  page: number
  pageSize: number
}>({
  keyword: '',
  type: 'all',
  page: 1,
  pageSize: 20
})

let searchTimer: ReturnType<typeof setTimeout> | undefined

const hasFilters = computed(() => filters.keyword.trim() !== '' || filters.type !== 'all')

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await projectApi.list({
      keyword: filters.keyword.trim() || undefined,
      type: filters.type,
      page: filters.page,
      pageSize: filters.pageSize
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
  } finally {
    loading.value = false
  }
}

watch(
  () => filters.keyword,
  () => {
    if (searchTimer) {
      clearTimeout(searchTimer)
    }
    searchTimer = setTimeout(() => {
      filters.page = 1
      load()
    }, 300)
  }
)

function onTypeChange(value: unknown) {
  if (value === 'all' || value === 'company_interview' || value === 'case_interview') {
    filters.type = value
    filters.page = 1
    load()
  }
}

function clearFilters() {
  if (searchTimer) {
    clearTimeout(searchTimer)
  }
  filters.keyword = ''
  filters.type = 'all'
  filters.page = 1
  load()
}

function onPageChange(page: number) {
  filters.page = page
  load()
}

function openProject(row: any) {
  router.push(`/projects/${row.id}/overview`)
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.projects')" :subtitle="t('projects.subtitle')">
      <template #actions>
        <el-button type="primary" @click="router.push('/projects/new')">
          {{ t('projects.create') }}
        </el-button>
      </template>
    </PageHeader>

    <el-card shadow="never" class="page-card">
      <div class="filter-bar">
        <el-input
          v-model="filters.keyword"
          :placeholder="t('projects.filters.searchPlaceholder')"
          clearable
          class="filter-search"
        />
        <el-select
          :model-value="filters.type"
          class="filter-type"
          @update:model-value="onTypeChange"
        >
          <el-option :label="t('projects.filters.all')" value="all" />
          <el-option
            :label="t('projects.type.company_interview')"
            value="company_interview"
          />
          <el-option :label="t('projects.type.case_interview')" value="case_interview" />
        </el-select>
        <el-button :disabled="!hasFilters" @click="clearFilters">
          {{ t('projects.filters.clear') }}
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
          <el-button size="small" @click="load">{{ t('common.retry') }}</el-button>
        </template>
      </el-alert>

      <el-table
        v-loading="loading"
        :data="items"
        class="project-table"
        @row-click="openProject"
      >
        <el-table-column :label="t('projects.table.name')" min-width="240">
          <template #default="{ row }">
            <div class="project-name-cell">
              <div class="project-name-company">{{ row.companyName }}</div>
              <div class="project-name-position">
                {{ (row.projectType === 'case_interview' ? row.caseTitle : row.jobTitle) || '—' }}
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column :label="t('projects.table.type')" width="120">
          <template #default="{ row }">
            <el-tag :type="projectTypeTagType(row.projectType)" effect="light">
              {{ t(`projects.type.${row.projectType}`) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column
          :label="t('projects.table.company')"
          prop="companyName"
          min-width="160"
        />
        <el-table-column :label="t('projects.table.position')" min-width="160">
          <template #default="{ row }">
            {{ row.projectType === 'case_interview' ? row.caseTitle : row.jobTitle }}
          </template>
        </el-table-column>
        <el-table-column :label="t('projects.table.rounds')" width="110">
          <template #default="{ row }">{{ row.roundCount }} / 3</template>
        </el-table-column>
        <el-table-column :label="t('projects.table.nextInterview')" width="130">
          <template #default="{ row }">{{ formatDate(row.nextInterviewDate) }}</template>
        </el-table-column>
        <el-table-column :label="t('projects.table.updatedAt')" width="170">
          <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column :label="t('projects.table.actions')" width="100" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openProject(row)">
              {{ t('projects.table.open') }}
            </el-button>
          </template>
        </el-table-column>

        <template #empty>
          <el-empty
            :description="
              hasFilters ? t('projects.empty.noResult') : t('projects.empty.noProjects')
            "
          >
            <p class="muted">
              {{
                hasFilters
                  ? t('projects.empty.noResultHint')
                  : t('projects.empty.noProjectsHint')
              }}
            </p>
            <el-button v-if="!hasFilters" type="primary" @click="router.push('/projects/new')">
              {{ t('projects.create') }}
            </el-button>
            <el-button v-else @click="clearFilters">
              {{ t('projects.filters.clear') }}
            </el-button>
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

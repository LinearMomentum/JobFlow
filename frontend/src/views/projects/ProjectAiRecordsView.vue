<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import ProjectDetailHeader from '@/components/domain/ProjectDetailHeader.vue'
import { aiApi } from '@/api/ai'
import { projectApi } from '@/api/projects'
import type { AiRecord } from '@/types/ai'
import type { Project } from '@/types/project'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'
import type { TagType } from '@/utils/project'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const projectId = computed(() => Number(route.params.id))

const loading = ref(true)
const loadError = ref('')
const project = ref<Project | null>(null)
const records = ref<AiRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)

const sceneGroups: Record<string, string> = {
  self_intro_initial: 'rewrite',
  self_intro_rewrite: 'rewrite',
  reverse_question_initial: 'reverse',
  reverse_question_rewrite: 'reverse',
  interview_review: 'review',
  qa_translation: 'translation'
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, pageData] = await Promise.all([
      projectApi.get(projectId.value),
      aiApi.listRecords(projectId.value, { page: page.value, pageSize: pageSize.value })
    ])
    project.value = projectData
    records.value = pageData.items
    total.value = pageData.total
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    records.value = []
  } finally {
    loading.value = false
  }
}

function onPageChange(nextPage: number) {
  page.value = nextPage
  load()
}

function sceneGroup(sceneType: string) {
  return sceneGroups[sceneType] ?? 'rewrite'
}

function sceneLabel(sceneType: string) {
  return t(`projects.aiRecord.types.${sceneGroup(sceneType)}`)
}

function sceneTagType(sceneType: string): TagType {
  switch (sceneGroup(sceneType)) {
    case 'reverse':
      return 'warning'
    case 'review':
      return 'success'
    case 'translation':
      return 'info'
    default:
      return 'primary'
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
      <ProjectDetailHeader :project="project" active-tab="ai-records" />

      <el-alert type="info" show-icon :closable="false" class="mb-16">
        {{ t('projects.aiRecord.contextHint') }}
      </el-alert>

      <el-card v-loading="loading" shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.aiRecord.title') }}</h3>
            <span class="muted small">
              {{ t('projects.aiRecord.count', { n: total }) }}
            </span>
          </div>
        </template>

        <div v-if="records.length" class="ai-record-list">
          <div v-for="record in records" :key="record.id" class="ai-record">
            <div class="ai-record-meta">
              <el-tag :type="sceneTagType(record.sceneType)" effect="light">
                {{ sceneLabel(record.sceneType) }}
              </el-tag>
              <span class="muted small">{{ formatDateTime(record.createdAt) }}</span>
            </div>
            <div class="ai-message user">
              <div class="ai-avatar">{{ t('projects.aiRecord.you') }}</div>
              <div class="ai-bubble">{{ record.triggerText }}</div>
            </div>
            <div class="ai-message ai">
              <div class="ai-avatar">AI</div>
              <div class="ai-bubble">{{ record.resultText }}</div>
            </div>
          </div>
        </div>
        <el-empty v-else :description="t('projects.aiRecord.empty')">
          <p class="muted">{{ t('projects.aiRecord.emptyHint') }}</p>
        </el-empty>

        <div v-if="total > pageSize" class="pagination-bar">
          <el-pagination
            :current-page="page"
            :page-size="pageSize"
            :total="total"
            layout="total, prev, pager, next"
            @current-change="onPageChange"
          />
        </div>
      </el-card>
    </template>
  </section>
</template>

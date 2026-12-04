<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import { projectApi } from '@/api/projects'
import type { Project } from '@/types/project'
import { errorMessage } from '@/utils/error'

type TabName = 'overview' | 'self-intro' | 'rounds' | 'ai-records'

const props = defineProps<{
  project: Project
  activeTab: TabName
}>()

const router = useRouter()
const { t } = useI18n()

const deleting = ref(false)

const tabRoutes: Record<TabName, (projectId: number) => string> = {
  overview: (projectId) => `/projects/${projectId}/overview`,
  'self-intro': (projectId) => `/projects/${projectId}/self-intro`,
  rounds: (projectId) => `/projects/${projectId}/rounds`,
  'ai-records': (projectId) => `/projects/${projectId}/ai-records`
}

function onTabChange(name: string | number) {
  const tab = String(name) as TabName
  const resolve = tabRoutes[tab]
  if (resolve) {
    router.push(resolve(props.project.id))
  }
}

function editProject() {
  router.push(`/projects/${props.project.id}/edit`)
}

async function removeProject() {
  try {
    await ElMessageBox.confirm(
      t('projects.messages.deleteProjectConfirm', { name: props.project.projectName }),
      t('projects.messages.deleteProjectTitle'),
      {
        type: 'warning',
        confirmButtonText: t('common.delete'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }

  deleting.value = true
  try {
    await projectApi.remove(props.project.id)
    ElMessage.success(t('projects.messages.projectDeleteSuccess'))
    router.push('/projects')
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <section class="project-detail">
    <el-button link class="back-link" @click="router.push('/projects')">
      ← {{ t('projects.detail.back') }}
    </el-button>

    <div class="project-hero">
      <div class="project-hero-main">
        <div class="project-hero-tags">
          <el-tag :type="project.projectType === 'case_interview' ? 'warning' : 'primary'" effect="light">
            {{ t(`projects.type.${project.projectType}`) }}
          </el-tag>
          <el-tag type="info" effect="plain">
            {{ t('projects.detail.roundProgress', { n: project.roundCount }) }}
          </el-tag>
        </div>
        <h2 class="project-hero-title">{{ project.projectName }}</h2>
        <p class="project-hero-subtitle">
          {{ project.companyName }}
          <span v-if="project.companyNature"> · {{ project.companyNature }}</span>
        </p>
      </div>
      <div class="project-hero-actions">
        <el-button @click="editProject">{{ t('projects.detail.edit') }}</el-button>
        <el-button type="danger" plain :loading="deleting" @click="removeProject">
          {{ t('projects.messages.deleteProjectTitle') }}
        </el-button>
      </div>
    </div>

    <el-tabs :model-value="activeTab" class="project-tabs" @tab-change="onTabChange">
      <el-tab-pane :label="t('projects.detail.overview')" name="overview" />
      <el-tab-pane :label="t('projects.detail.selfIntro')" name="self-intro" />
      <el-tab-pane :label="t('projects.detail.rounds')" name="rounds" />
      <el-tab-pane :label="t('projects.detail.aiRecords')" name="ai-records" />
    </el-tabs>
  </section>
</template>

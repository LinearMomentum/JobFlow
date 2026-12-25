<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import type { Project, Round } from '@/types/project'
import { formatInterview } from '@/utils/date'
import { roundStatusTagType } from '@/utils/project'

type TabName = 'reverse' | 'interview' | 'review'

const props = defineProps<{
  project: Project
  round: Round
  activeTab: TabName
}>()

const router = useRouter()
const { t } = useI18n()

function onTabChange(name: string | number) {
  const tab = String(name)
  if (tab !== 'reverse' && tab !== 'interview' && tab !== 'review') {
    return
  }
  router.push(`/projects/${props.project.id}/rounds/${props.round.id}/${tab}`)
}
</script>

<template>
  <section class="round-detail">
    <el-button
      link
      class="back-link"
      @click="router.push(`/projects/${project.id}/rounds`)"
    >
      ← {{ t('projects.roundDetail.back') }}
    </el-button>

    <div class="project-hero">
      <div class="project-hero-main">
        <div class="project-hero-tags">
          <el-tag type="info" effect="plain">{{ project.projectName }}</el-tag>
          <el-tag :type="roundStatusTagType(round.status)" effect="light">
            {{ t(`projects.roundStatus.${round.status}`) }}
          </el-tag>
        </div>
        <h2 class="project-hero-title">{{ round.name }}</h2>
        <p class="project-hero-subtitle">
          {{ formatInterview(round.interviewDate, round.interviewTime) }} ·
          {{ t('projects.rounds.durationValue', { n: round.plannedDurationMinutes }) }} ·
          {{ project.companyName }}
        </p>
      </div>
    </div>

    <el-tabs :model-value="activeTab" class="project-tabs" @tab-change="onTabChange">
      <el-tab-pane :label="t('projects.roundDetail.reverse')" name="reverse" />
      <el-tab-pane :label="t('projects.roundDetail.interview')" name="interview" />
      <el-tab-pane :label="t('projects.roundDetail.review')" name="review" />
    </el-tabs>
  </section>
</template>

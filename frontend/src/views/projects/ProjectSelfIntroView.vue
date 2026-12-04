<script setup lang="ts">
// P-04 项目详情 - 自我介绍
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRawFile, UploadRequestOptions } from 'element-plus'

import ProjectDetailHeader from '@/components/domain/ProjectDetailHeader.vue'
import { aiApi } from '@/api/ai'
import { projectApi } from '@/api/projects'
import { selfIntroApi } from '@/api/selfIntro'
import type { AiConfig } from '@/types/ai'
import type { Project } from '@/types/project'
import type { Attachment, SelfIntro } from '@/types/selfIntro'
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
const intro = ref<SelfIntro | null>(null)
const aiConfig = ref<AiConfig | null>(null)

const finalText = ref('')
const pendingText = ref('')
const finalBaseline = ref('')
const pendingBaseline = ref('')

const savingFinal = ref(false)
const savingPending = ref(false)
const rewriting = ref(false)
const adopting = ref(false)
const discarding = ref(false)
const uploading = ref(false)
const pollTimer = ref<ReturnType<typeof setTimeout> | null>(null)

const hasFinal = computed(() => Boolean(intro.value?.finalContent?.trim()))
const hasPending = computed(() => Boolean(intro.value?.pendingContent?.trim()))
const aiConfigured = computed(() => aiConfig.value?.configured === true)
const draftStatus = computed(() => intro.value?.draftStatus ?? 'none')
const isGenerating = computed(() => draftStatus.value === 'generating')
const canRewrite = computed(
  () => aiConfigured.value && hasFinal.value && !isGenerating.value && !rewriting.value
)
const isDirty = computed(
  () => finalText.value !== finalBaseline.value || pendingText.value !== pendingBaseline.value
)

const statusTag = computed<{ key: string; type: TagType }>(() => {
  if (hasPending.value) {
    return { key: 'pending', type: 'warning' }
  }
  if (hasFinal.value) {
    return { key: 'final', type: 'success' }
  }
  switch (draftStatus.value) {
    case 'generating':
      return { key: 'generating', type: 'info' }
    case 'not_generated':
      return { key: 'not_generated', type: 'info' }
    case 'failed':
      return { key: 'failed', type: 'danger' }
    case 'generated':
      return { key: 'pending', type: 'warning' }
    default:
      return { key: 'none', type: 'info' }
  }
})

const pendingSourceLabel = computed(() => {
  if (intro.value?.pendingSource === 'rewrite') {
    return t('projects.selfIntro.sourceRewrite')
  }
  return t('projects.selfIntro.sourceInitial')
})

function applySelfIntro(data: SelfIntro) {
  intro.value = data
  finalText.value = data.finalContent ?? ''
  pendingText.value = data.pendingContent ?? ''
  finalBaseline.value = finalText.value
  pendingBaseline.value = pendingText.value
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [projectData, introData, config] = await Promise.all([
      projectApi.get(projectId.value),
      selfIntroApi.get(projectId.value),
      aiApi.getConfig().catch(() => null)
    ])
    project.value = projectData
    aiConfig.value = config
    applySelfIntro(introData)
    schedulePolling()
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
    project.value = null
    intro.value = null
  } finally {
    loading.value = false
  }
}

async function reloadIntro() {
  const data = await selfIntroApi.get(projectId.value)
  applySelfIntro(data)
  schedulePolling()
}

function stopPolling() {
  if (pollTimer.value) {
    clearTimeout(pollTimer.value)
    pollTimer.value = null
  }
}

function schedulePolling() {
  stopPolling()
  if (draftStatus.value !== 'generating' || !intro.value?.draftTaskId) {
    return
  }
  pollTimer.value = setTimeout(pollTask, 1500)
}

async function pollTask() {
  const taskId = intro.value?.draftTaskId
  if (!taskId) {
    return
  }
  try {
    const task = await aiApi.getTask(taskId)
    if (['succeeded', 'failed', 'interrupted'].includes(task.status)) {
      stopPolling()
      await reloadIntro()
      if (task.status === 'succeeded') {
        ElMessage.success(t('projects.selfIntro.generatedSuccess'))
      } else if (task.status === 'failed') {
        ElMessage.error(task.errorMessage || t('projects.selfIntro.generatedFailed'))
      }
      return
    }
  } catch {
    // 轮询失败时继续尝试
  }
  if (draftStatus.value === 'generating') {
    pollTimer.value = setTimeout(pollTask, 2000)
  }
}

async function saveFinal() {
  if (!finalText.value.trim()) {
    ElMessage.warning(t('projects.selfIntro.contentRequired'))
    return
  }
  savingFinal.value = true
  try {
    applySelfIntro(await selfIntroApi.saveFinal(projectId.value, finalText.value))
    ElMessage.success(t('projects.messages.updateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    savingFinal.value = false
  }
}

async function savePending() {
  if (!pendingText.value.trim()) {
    ElMessage.warning(t('projects.selfIntro.contentRequired'))
    return
  }
  savingPending.value = true
  try {
    applySelfIntro(await selfIntroApi.savePending(projectId.value, pendingText.value))
    ElMessage.success(t('projects.messages.updateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    savingPending.value = false
  }
}

async function rewrite() {
  if (!canRewrite.value) {
    return
  }
  if (hasPending.value) {
    try {
      await ElMessageBox.confirm(
        t('projects.selfIntro.rewriteOverwriteConfirm'),
        t('projects.selfIntro.rewriteOverwriteTitle'),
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
    applySelfIntro(
      await selfIntroApi.rewrite(projectId.value, hasPending.value)
    )
    ElMessage.success(t('projects.selfIntro.generatedSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.selfIntro.generatedFailed')))
  } finally {
    rewriting.value = false
  }
}

async function retryGeneration() {
  const taskId = intro.value?.draftTaskId
  if (!taskId) {
    return
  }
  try {
    await aiApi.retryTask(taskId)
    await reloadIntro()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.selfIntro.generatedFailed')))
  }
}

async function adoptPending() {
  try {
    await ElMessageBox.confirm(
      t('projects.selfIntro.adoptConfirm'),
      t('projects.selfIntro.adoptConfirmTitle'),
      {
        type: 'warning',
        confirmButtonText: t('projects.selfIntro.adopt'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  adopting.value = true
  try {
    applySelfIntro(await selfIntroApi.adopt(projectId.value))
    ElMessage.success(t('projects.messages.updateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    adopting.value = false
  }
}

async function discardPending() {
  try {
    await ElMessageBox.confirm(
      t('projects.selfIntro.discardConfirm'),
      t('projects.selfIntro.discardConfirmTitle'),
      {
        type: 'warning',
        confirmButtonText: t('projects.selfIntro.discard'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  discarding.value = true
  try {
    applySelfIntro(await selfIntroApi.discard(projectId.value))
    ElMessage.success(t('projects.messages.updateSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    discarding.value = false
  }
}

function beforeUpload(file: UploadRawFile) {
  const name = file.name.toLowerCase()
  if (!name.endsWith('.doc') && !name.endsWith('.docx')) {
    ElMessage.warning(t('projects.selfIntro.unsupportedFile'))
    return false
  }
  if (file.size > 20 * 1024 * 1024) {
    ElMessage.warning(t('projects.selfIntro.fileTooLarge'))
    return false
  }
  return true
}

async function uploadFile(options: UploadRequestOptions) {
  uploading.value = true
  try {
    await selfIntroApi.uploadAttachment(projectId.value, options.file)
    ElMessage.success(t('projects.selfIntro.uploadSuccess'))
    await reloadIntro()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.selfIntro.uploadFailed')))
  } finally {
    uploading.value = false
  }
}

function downloadAttachment(attachment: any) {
  const link = document.createElement('a')
  link.href = attachment.downloadUrl
  link.rel = 'noopener'
  document.body.appendChild(link)
  link.click()
  link.remove()
}

async function deleteAttachment(attachment: any) {
  try {
    await ElMessageBox.confirm(
      t('projects.selfIntro.deleteAttachmentConfirm', { name: attachment.originalName }),
      t('projects.selfIntro.deleteAttachmentTitle'),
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
    await selfIntroApi.deleteAttachment(projectId.value, attachment.id)
    ElMessage.success(t('common.delete'))
    await reloadIntro()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  }
}

function formatFileSize(bytes: number) {
  if (bytes < 1024) {
    return `${bytes} B`
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

onBeforeRouteLeave(async () => {
  if (!isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('projects.selfIntro.unsavedConfirm'),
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

onBeforeUnmount(stopPolling)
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

    <template v-else-if="project && intro">
      <ProjectDetailHeader :project="project" active-tab="self-intro" />

      <el-alert
        v-if="!aiConfigured"
        type="warning"
        show-icon
        :closable="false"
        class="mb-16"
      >
        <template #default>
          <span>{{ t('projects.selfIntro.aiUnavailable') }}</span>
          <el-button link type="primary" @click="router.push('/settings/ai')">
            {{ t('projects.selfIntro.goSettings') }}
          </el-button>
        </template>
      </el-alert>

      <el-alert
        v-if="isGenerating"
        type="info"
        show-icon
        :closable="false"
        class="mb-16"
      >
        {{ t('projects.selfIntro.generating') }}
      </el-alert>

      <el-alert
        v-else-if="draftStatus === 'failed' && intro.draftTaskId"
        type="error"
        show-icon
        :closable="false"
        class="mb-16"
      >
        <template #default>
          <span>{{ t('projects.selfIntro.generatedFailed') }}</span>
          <el-button link type="primary" @click="retryGeneration">
            {{ t('projects.selfIntro.retryTask') }}
          </el-button>
        </template>
      </el-alert>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.selfIntro.finalTitle') }}</h3>
            <el-tag :type="statusTag.type" effect="light">
              {{ t(`projects.selfIntroStatus.${statusTag.key}`) }}
            </el-tag>
          </div>
        </template>
        <el-input
          v-model="finalText"
          type="textarea"
          :rows="10"
          maxlength="100000"
          show-word-limit
          :placeholder="t('projects.selfIntro.finalPlaceholder')"
        />
        <div class="form-actions-bar">
          <el-button type="primary" :loading="savingFinal" @click="saveFinal">
            {{ t('projects.selfIntro.saveFinal') }}
          </el-button>
          <el-button :loading="rewriting" :disabled="!canRewrite" @click="rewrite">
            {{ rewriting ? t('projects.selfIntro.rewriteRunning') : t('projects.selfIntro.rewrite') }}
          </el-button>
        </div>
        <p class="hint">
          {{ t('projects.selfIntro.finalHint') }}
          <span v-if="!hasFinal"> · {{ t('projects.selfIntro.rewrite') }} 需要先保存最终版。</span>
        </p>
      </el-card>

      <el-card v-if="hasPending" shadow="never" class="page-card pending-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.selfIntro.pendingTitle') }}</h3>
              <p v-if="intro.pendingGeneratedAt" class="section-sub">
                {{
                  t('projects.selfIntro.generatedAt', {
                    time: formatDateTime(intro.pendingGeneratedAt)
                  })
                }}
              </p>
            </div>
            <el-tag type="warning" effect="light">{{ pendingSourceLabel }}</el-tag>
          </div>
        </template>
        <el-input
          v-model="pendingText"
          type="textarea"
          :rows="10"
          maxlength="100000"
          show-word-limit
        />
        <div class="form-actions-bar">
          <el-button :loading="savingPending" @click="savePending">
            {{ t('projects.selfIntro.savePending') }}
          </el-button>
          <el-button type="primary" :loading="adopting" @click="adoptPending">
            {{ t('projects.selfIntro.adopt') }}
          </el-button>
          <el-button type="danger" plain :loading="discarding" @click="discardPending">
            {{ t('projects.selfIntro.discard') }}
          </el-button>
        </div>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <div>
              <h3>{{ t('projects.selfIntro.attachmentsTitle') }}</h3>
              <p class="section-sub">{{ t('projects.selfIntro.attachmentHint') }}</p>
            </div>
            <el-upload
              :show-file-list="false"
              :http-request="uploadFile"
              :before-upload="beforeUpload"
              accept=".doc,.docx"
            >
              <el-button :loading="uploading" :disabled="uploading">
                {{ t('projects.selfIntro.upload') }}
              </el-button>
            </el-upload>
          </div>
        </template>

        <el-table :data="intro.attachments">
          <el-table-column prop="originalName" :label="t('projects.selfIntro.name')" min-width="220" />
          <el-table-column :label="t('projects.selfIntro.size')" width="110">
            <template #default="{ row }">{{ formatFileSize(row.fileSizeBytes) }}</template>
          </el-table-column>
          <el-table-column :label="t('projects.selfIntro.createdAt')" width="170">
            <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column :label="t('projects.table.actions')" width="150">
            <template #default="{ row }">
              <el-button link type="primary" @click="downloadAttachment(row)">
                {{ t('projects.selfIntro.download') }}
              </el-button>
              <el-button link type="danger" @click="deleteAttachment(row)">
                {{ t('projects.selfIntro.deleteAttachment') }}
              </el-button>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty :description="t('common.empty')" />
          </template>
        </el-table>
      </el-card>
    </template>
  </section>
</template>

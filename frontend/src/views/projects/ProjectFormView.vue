<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { projectApi } from '@/api/projects'
import type { ProjectPayload, ProjectType } from '@/types/project'
import { errorMessage } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const isEdit = computed(() => route.name === 'project-edit')
const projectId = computed(() => Number(route.params.id))

const formRef = ref<FormInstance>()
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const baseline = ref('')

const form = reactive({
  projectType: 'company_interview' as ProjectType,
  applicationPlatform: '',
  companyName: '',
  companyNature: '',
  companyAddress: '',
  companyScope: '',
  jobTitle: '',
  jobDescription: '',
  caseTitle: '',
  caseDescription: ''
})

function currentSnapshot(): string {
  return JSON.stringify(form)
}

const isDirty = computed(() => currentSnapshot() !== baseline.value)

const rules = computed<FormRules>(() => {
  const result: FormRules = {
    projectType: [
      { required: true, message: t('projects.validation.projectTypeRequired'), trigger: 'change' }
    ],
    companyName: [
      { required: true, message: t('projects.validation.companyNameRequired'), trigger: 'blur' }
    ]
  }
  if (form.projectType === 'company_interview') {
    result.jobTitle = [
      { required: true, message: t('projects.validation.jobTitleRequired'), trigger: 'blur' }
    ]
    result.jobDescription = [
      { required: true, message: t('projects.validation.jobDescriptionRequired'), trigger: 'blur' }
    ]
  } else {
    result.caseTitle = [
      { required: true, message: t('projects.validation.caseTitleRequired'), trigger: 'blur' }
    ]
    result.caseDescription = [
      { required: true, message: t('projects.validation.caseDescriptionRequired'), trigger: 'blur' }
    ]
  }
  return result
})

async function load() {
  loadError.value = ''
  if (!isEdit.value) {
    baseline.value = currentSnapshot()
    return
  }
  loading.value = true
  try {
    const project = await projectApi.get(projectId.value)
    form.projectType = project.projectType
    form.applicationPlatform = project.applicationPlatform ?? ''
    form.companyName = project.companyName
    form.companyNature = project.companyNature ?? ''
    form.companyAddress = project.companyAddress ?? ''
    form.companyScope = project.companyScope ?? ''
    form.jobTitle = project.jobTitle ?? ''
    form.jobDescription = project.jobDescription ?? ''
    form.caseTitle = project.caseTitle ?? ''
    form.caseDescription = project.caseDescription ?? ''
    baseline.value = currentSnapshot()
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }

  const payload: ProjectPayload = {
    projectType: form.projectType,
    applicationPlatform: form.applicationPlatform.trim() || null,
    companyName: form.companyName,
    companyNature: form.companyNature,
    companyAddress: form.companyAddress,
    companyScope: form.companyScope,
    jobTitle: form.jobTitle,
    jobDescription: form.jobDescription,
    caseTitle: form.caseTitle,
    caseDescription: form.caseDescription
  }

  saving.value = true
  try {
    if (isEdit.value) {
      await projectApi.update(projectId.value, payload)
      ElMessage.success(t('projects.messages.updateSuccess'))
      baseline.value = currentSnapshot()
      router.push(`/projects/${projectId.value}/overview`)
    } else {
      const result = await projectApi.create(payload)
      ElMessage.success(t('projects.messages.createSuccess'))
      baseline.value = currentSnapshot()
      router.push(`/projects/${result.project.id}/overview`)
    }
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    saving.value = false
  }
}

function onProjectTypeChange(value: string | number | boolean | undefined) {
  form.projectType = value === 'case_interview' ? 'case_interview' : 'company_interview'
}

function cancel() {
  if (isEdit.value) {
    router.push(`/projects/${projectId.value}/overview`)
  } else {
    router.push('/projects')
  }
}

onBeforeRouteLeave(async () => {
  if (saving.value || !isDirty.value) {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('projects.messages.unsavedConfirm'),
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

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader
      :title="isEdit ? t('projects.editTitle') : t('projects.newTitle')"
      :subtitle="t('projects.formSubtitle')"
    >
      <template #actions>
        <el-button @click="cancel">{{ t('projects.form.cancel') }}</el-button>
      </template>
    </PageHeader>

    <el-alert
      v-if="loadError"
      :title="loadError"
      type="error"
      show-icon
      :closable="false"
    >
      <template #default>
        <el-button size="small" @click="load">{{ t('common.retry') }}</el-button>
      </template>
    </el-alert>

    <el-form
      ref="formRef"
      v-loading="loading"
      :model="form"
      :rules="rules"
      label-position="top"
      class="project-form"
    >
      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.form.typeSection') }}</h3>
            <span class="muted small">{{ t('projects.form.typeHint') }}</span>
          </div>
        </template>
        <el-form-item prop="projectType">
          <el-radio-group
            :model-value="form.projectType"
            @update:model-value="onProjectTypeChange"
          >
            <el-radio-button value="company_interview">
              {{ t('projects.type.company_interview') }}
            </el-radio-button>
            <el-radio-button value="case_interview">
              {{ t('projects.type.case_interview') }}
            </el-radio-button>
          </el-radio-group>
        </el-form-item>
        <p class="hint">{{ t('projects.form.typeChangeHint') }}</p>
        <el-form-item :label="t('projects.form.applicationPlatform')" prop="applicationPlatform">
          <el-input
            v-model="form.applicationPlatform"
            maxlength="100"
            clearable
            :placeholder="t('projects.form.placeholders.applicationPlatform')"
          />
        </el-form-item>
      </el-card>

      <el-card shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.form.companySection') }}</h3>
            <span class="muted small">{{ t('projects.form.companyHint') }}</span>
          </div>
        </template>

        <div class="form-grid">
          <el-form-item :label="t('projects.form.companyName')" prop="companyName">
            <el-input
              v-model="form.companyName"
              maxlength="200"
              :placeholder="t('projects.form.placeholders.companyName')"
            />
          </el-form-item>
          <el-form-item :label="t('projects.form.companyNature')">
            <el-input
              v-model="form.companyNature"
              maxlength="100"
              :placeholder="t('projects.form.placeholders.companyNature')"
            />
          </el-form-item>
          <el-form-item :label="t('projects.form.companyAddress')">
            <el-input
              v-model="form.companyAddress"
              maxlength="300"
              :placeholder="t('projects.form.placeholders.companyAddress')"
            />
          </el-form-item>
          <el-form-item :label="t('projects.form.companyScope')" class="form-grid-full">
            <el-input
              v-model="form.companyScope"
              type="textarea"
              :rows="3"
              maxlength="100000"
              :placeholder="t('projects.form.placeholders.companyScope')"
            />
          </el-form-item>
        </div>
      </el-card>

      <el-card v-if="form.projectType === 'company_interview'" shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.form.positionSection') }}</h3>
            <span class="muted small">{{ t('projects.form.positionHint') }}</span>
          </div>
        </template>

        <el-form-item :label="t('projects.form.jobTitle')" prop="jobTitle">
          <el-input
            v-model="form.jobTitle"
            maxlength="200"
            :placeholder="t('projects.form.placeholders.jobTitle')"
          />
        </el-form-item>
        <el-form-item :label="t('projects.form.jobDescription')" prop="jobDescription">
          <el-input
            v-model="form.jobDescription"
            type="textarea"
            :rows="6"
            maxlength="100000"
            :placeholder="t('projects.form.placeholders.jobDescription')"
          />
        </el-form-item>
      </el-card>

      <el-card v-else shadow="never" class="page-card">
        <template #header>
          <div class="section-head">
            <h3>{{ t('projects.form.caseSection') }}</h3>
            <span class="muted small">{{ t('projects.form.caseHint') }}</span>
          </div>
        </template>

        <el-form-item :label="t('projects.form.caseTitle')" prop="caseTitle">
          <el-input
            v-model="form.caseTitle"
            maxlength="200"
            :placeholder="t('projects.form.placeholders.caseTitle')"
          />
        </el-form-item>
        <el-form-item :label="t('projects.form.caseDescription')" prop="caseDescription">
          <el-input
            v-model="form.caseDescription"
            type="textarea"
            :rows="6"
            maxlength="100000"
            :placeholder="t('projects.form.placeholders.caseDescription')"
          />
        </el-form-item>
      </el-card>
    </el-form>

    <div class="form-actions-bar">
      <el-button type="primary" :loading="saving" @click="submit">
        {{ isEdit ? t('projects.form.save') : t('projects.form.create') }}
      </el-button>
      <el-button @click="cancel">{{ t('projects.form.cancel') }}</el-button>
    </div>
  </section>
</template>

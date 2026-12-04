<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { aiApi } from '@/api/ai'
import type { AiConfig, ConnectionTestResult } from '@/types/ai'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'
import type { TagType } from '@/utils/project'

const { t } = useI18n()

const loading = ref(true)
const saving = ref(false)
const testing = ref(false)
const loadError = ref('')
const config = ref<AiConfig | null>(null)
const testResult = ref<ConnectionTestResult | null>(null)

const form = reactive({
  endpoint: '',
  model: '',
  apiKey: '',
  enabled: false,
  clearApiKey: false
})

const configured = computed(() => config.value?.configured === true)
const hasApiKey = computed(() => config.value?.hasApiKey === true)

const statusTag = computed<{ text: string; type: TagType }>(() => {
  const status = config.value?.lastTestStatus ?? 'not_tested'
  if (status === 'success') {
    return { text: t('settings.testStatus.success'), type: 'success' }
  }
  if (status === 'failed') {
    return { text: t('settings.testStatus.failed'), type: 'danger' }
  }
  return { text: t('settings.testStatus.not_tested'), type: 'info' }
})

function applyConfig(data: AiConfig) {
  config.value = data
  form.endpoint = data.endpoint ?? ''
  form.model = data.model ?? ''
  form.apiKey = ''
  form.enabled = data.enabled
  form.clearApiKey = false
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    applyConfig(await aiApi.getConfig())
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
  } finally {
    loading.value = false
  }
}

async function save() {
  if (
    form.enabled
    && (!form.endpoint.trim()
      || !form.model.trim()
      || (!form.apiKey.trim() && (!hasApiKey.value || form.clearApiKey)))
  ) {
    ElMessage.warning(t('settings.requiredWhenEnabled'))
    return
  }

  saving.value = true
  try {
    const data = await aiApi.updateConfig({
      endpoint: form.endpoint.trim() || null,
      model: form.model.trim() || null,
      enabled: form.enabled,
      clearApiKey: form.clearApiKey,
      ...(form.apiKey.trim() ? { apiKey: form.apiKey.trim() } : {})
    })
    applyConfig(data)
    testResult.value = null
    ElMessage.success(t('settings.saveSuccess'))
  } catch (error) {
    ElMessage.error(errorMessage(error, t('settings.saveFailed')))
  } finally {
    saving.value = false
  }
}

async function testConnection() {
  if (!configured.value) {
    ElMessage.warning(t('settings.testNeedsSave'))
    return
  }
  testing.value = true
  try {
    const result = await aiApi.testConnection()
    testResult.value = result
    if (result.connected) {
      ElMessage.success(t('settings.testSuccess'))
    } else {
      ElMessage.error(t('settings.testFailed', { message: result.message }))
    }
    applyConfig(await aiApi.getConfig())
    testResult.value = result
  } catch (error) {
    ElMessage.error(errorMessage(error, t('settings.testFailed', { message: '' })))
  } finally {
    testing.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.aiSettings')" :subtitle="t('settings.subtitle')" />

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

    <el-card v-loading="loading" shadow="never" class="page-card">
      <template #header>
        <div class="section-head">
          <h3>{{ t('settings.statusTitle') }}</h3>
          <div class="status-tags">
            <el-tag :type="configured ? 'success' : 'info'" effect="light">
              {{ configured ? t('settings.configured') : t('settings.notConfigured') }}
            </el-tag>
            <el-tag :type="config?.enabled ? 'success' : 'info'" effect="plain">
              {{ config?.enabled ? t('settings.enabled') : t('settings.disabled') }}
            </el-tag>
            <el-tag :type="hasApiKey ? 'success' : 'info'" effect="plain">
              {{ hasApiKey ? t('settings.hasApiKey') : t('settings.noApiKey') }}
            </el-tag>
          </div>
        </div>
      </template>

      <el-descriptions :column="2" size="small" border>
        <el-descriptions-item :label="t('settings.lastTest')">
          <el-tag :type="statusTag.type" effect="light">{{ statusTag.text }}</el-tag>
        </el-descriptions-item>
        <el-descriptions-item :label="t('settings.testedAtLabel')">
          {{ config?.lastTestedAt ? formatDateTime(config.lastTestedAt) : '—' }}
        </el-descriptions-item>
      </el-descriptions>

      <el-alert
        v-if="testResult"
        :type="testResult.connected ? 'success' : 'error'"
        :title="testResult.connected
          ? t('settings.testSuccess')
          : t('settings.testFailed', { message: testResult.message })"
        :description="formatDateTime(testResult.testedAt)"
        show-icon
        :closable="false"
        class="mt-12"
      />
    </el-card>

    <el-card shadow="never" class="page-card">
      <template #header>
        <div class="section-head">
          <div>
            <h3>{{ t('settings.formTitle') }}</h3>
            <p class="section-sub">{{ t('settings.formHint') }}</p>
          </div>
        </div>
      </template>

      <el-form label-position="top">
        <el-form-item :label="t('settings.enabledLabel')">
          <el-switch v-model="form.enabled" />
        </el-form-item>
        <el-form-item :label="t('settings.endpoint')">
          <el-input
            v-model="form.endpoint"
            maxlength="500"
            :placeholder="t('settings.endpointPlaceholder')"
          />
          <p class="hint">{{ t('settings.endpointHint') }}</p>
        </el-form-item>
        <el-form-item :label="t('settings.model')">
          <el-input
            v-model="form.model"
            maxlength="100"
            :placeholder="t('settings.modelPlaceholder')"
          />
        </el-form-item>
        <el-form-item :label="t('settings.apiKey')">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            maxlength="4096"
            :placeholder="hasApiKey ? t('settings.apiKeyKeep') : t('settings.apiKeyPlaceholder')"
          />
        </el-form-item>
        <el-form-item v-if="hasApiKey">
          <el-checkbox v-model="form.clearApiKey">{{ t('settings.clearApiKey') }}</el-checkbox>
        </el-form-item>
      </el-form>

      <p class="hint">{{ t('settings.privacyHint') }}</p>
      <p class="hint">{{ t('settings.testUsesSaved') }}</p>

      <div class="form-actions-bar">
        <el-button type="primary" :loading="saving" @click="save">
          {{ t('settings.save') }}
        </el-button>
        <el-button :loading="testing" :disabled="!configured" @click="testConnection">
          {{ t('settings.test') }}
        </el-button>
      </div>
    </el-card>
  </section>
</template>

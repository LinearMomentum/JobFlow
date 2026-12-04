<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { bankApi } from '@/api/bank'
import type { ImportResult } from '@/types/bank'
import { errorMessage } from '@/utils/error'

const router = useRouter()
const { t } = useI18n()

const fileInput = ref<HTMLInputElement | null>(null)
const selectedFile = ref<File | null>(null)
const importing = ref(false)
const result = ref<ImportResult | null>(null)
const importError = ref('')

const MAX_FILE_BYTES = 10 * 1024 * 1024

const requiredFields = [
  'exam',
  'question_text',
  'option_a',
  'option_b',
  'option_c',
  'option_d',
  'answer'
]

const optionalFields = [
  'option_e',
  'option_f',
  'option_g',
  'option_h',
  'option_i',
  'option_j',
  'section',
  'year',
  'question_no',
  'category',
  'explanation',
  'image_urls',
  'source_url',
  'external_id',
  'passage_key',
  'passage_text',
  'passage_image_urls'
]

function chooseFile() {
  fileInput.value?.click()
}

function onFileChange(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]
  target.value = ''
  if (!file) {
    return
  }
  if (!file.name.toLowerCase().endsWith('.csv')) {
    ElMessage.warning(t('bank.importPage.invalidExtension'))
    return
  }
  if (file.size > MAX_FILE_BYTES) {
    ElMessage.warning(t('bank.importPage.fileTooLarge'))
    return
  }
  selectedFile.value = file
  result.value = null
  importError.value = ''
}

async function importNow() {
  if (!selectedFile.value) {
    ElMessage.warning(t('bank.importPage.fileRequired'))
    return
  }
  importing.value = true
  importError.value = ''
  result.value = null
  try {
    result.value = await bankApi.importCsv(selectedFile.value)
    if (result.value.failed > 0) {
      ElMessage.warning(t('bank.importPage.partialHint', {
        success: result.value.success,
        failed: result.value.failed
      }))
    }
    else {
      ElMessage.success(t('bank.importPage.successHint', { n: result.value.success }))
    }
  } catch (error) {
    importError.value = errorMessage(error, t('bank.importPage.importFailed'))
  } finally {
    importing.value = false
  }
}

function formatFileSize(size: number) {
  if (size < 1024) {
    return `${size} B`
  }
  if (size < 1024 * 1024) {
    return `${(size / 1024).toFixed(1)} KB`
  }
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}
</script>

<template>
  <section class="page">
    <PageHeader :title="t('bank.importPage.title')" :subtitle="t('bank.importPage.subtitle')">
      <template #actions>
        <el-button @click="router.push('/bank')">{{ t('bank.backHome') }}</el-button>
      </template>
    </PageHeader>

    <el-card shadow="never" class="page-card">
      <template #header>
        <div class="section-head">
          <div>
            <h3>{{ t('bank.importPage.fileTitle') }}</h3>
            <p class="section-sub">{{ t('bank.importPage.fileHint') }}</p>
          </div>
        </div>
      </template>

      <input
        ref="fileInput"
        type="file"
        accept=".csv,text/csv"
        class="hidden-file-input"
        @change="onFileChange"
      />

      <div class="import-file-row">
        <el-button @click="chooseFile">{{ t('bank.importPage.choose') }}</el-button>
        <span v-if="selectedFile" class="muted">
          {{ t('bank.importPage.selected', { name: selectedFile.name }) }}
          · {{ formatFileSize(selectedFile.size) }}
        </span>
        <span v-else class="muted">{{ t('bank.importPage.noFile') }}</span>
        <el-button
          type="primary"
          :loading="importing"
          :disabled="!selectedFile"
          @click="importNow"
        >
          {{ importing ? t('bank.importPage.importing') : t('bank.importPage.import') }}
        </el-button>
      </div>

      <el-alert
        v-if="importError"
        :title="importError"
        type="error"
        show-icon
        :closable="false"
        class="mt-12"
      />

      <div v-if="result" class="import-result">
        <h4>{{ t('bank.importPage.resultTitle') }}</h4>
        <div class="import-stats">
          <div class="import-stat">
            <div class="bank-stat-value">{{ result.total }}</div>
            <div class="bank-stat-label">{{ t('bank.importPage.total') }}</div>
          </div>
          <div class="import-stat success">
            <div class="bank-stat-value">{{ result.success }}</div>
            <div class="bank-stat-label">{{ t('bank.importPage.success') }}</div>
          </div>
          <div class="import-stat skipped">
            <div class="bank-stat-value">{{ result.skipped }}</div>
            <div class="bank-stat-label">{{ t('bank.importPage.skipped') }}</div>
          </div>
          <div class="import-stat failed">
            <div class="bank-stat-value">{{ result.failed }}</div>
            <div class="bank-stat-label">{{ t('bank.importPage.failed') }}</div>
          </div>
        </div>

        <template v-if="result.errors.length">
          <h4>{{ t('bank.importPage.errorsTitle') }}</h4>
          <el-table :data="result.errors" class="import-error-table">
            <el-table-column
              prop="rowNumber"
              :label="t('bank.importPage.rowNumber')"
              width="100"
            />
            <el-table-column
              prop="field"
              :label="t('bank.importPage.field')"
              width="160"
            />
            <el-table-column
              prop="message"
              :label="t('bank.importPage.message')"
            />
          </el-table>
        </template>
        <p v-else class="hint">{{ t('bank.importPage.noErrors') }}</p>
      </div>
    </el-card>

    <el-card shadow="never" class="page-card">
      <template #header>
        <div class="section-head">
          <div>
            <h3>{{ t('bank.importPage.columnsTitle') }}</h3>
            <p class="section-sub">{{ t('bank.importPage.columnsHint') }}</p>
          </div>
        </div>
      </template>

      <p class="hint">{{ t('bank.importPage.passageHint') }}</p>

      <el-table :data="[
        ...requiredFields.map((field) => ({ field, required: true })),
        ...optionalFields.map((field) => ({ field, required: false }))
      ]" class="field-table">
        <el-table-column :label="t('bank.importPage.field')" width="200">
          <template #default="{ row }">
            <code>{{ row.field }}</code>
          </template>
        </el-table-column>
        <el-table-column :label="t('bank.importPage.required')" width="100">
          <template #default="{ row }">
            <el-tag :type="row.required ? 'danger' : 'info'" effect="light">
              {{ row.required ? t('bank.importPage.requiredYes') : t('bank.importPage.requiredNo') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('bank.importPage.description')">
          <template #default="{ row }">{{ t(`bank.importPage.fields.${row.field}`) }}</template>
        </el-table-column>
      </el-table>
    </el-card>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { qualificationApi } from '@/api/qualifications'
import type { Qualification } from '@/types/qualification'
import { formatDate } from '@/utils/date'
import { errorMessage } from '@/utils/error'

const { t } = useI18n()

const loading = ref(true)
const loadError = ref('')
const items = ref<Qualification[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(20)

const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const saving = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  name: '',
  acquiredDate: '',
  score: ''
})

const dialogTitle = computed(() =>
  editingId.value === null
    ? t('qualifications.dialog.createTitle')
    : t('qualifications.dialog.editTitle')
)

const rules = computed<FormRules>(() => ({
  name: [
    {
      required: true,
      message: t('qualifications.validation.nameRequired'),
      trigger: 'blur'
    }
  ],
  acquiredDate: [
    {
      required: true,
      message: t('qualifications.validation.dateRequired'),
      trigger: 'change'
    }
  ]
}))

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const result = await qualificationApi.list({
      page: page.value,
      pageSize: pageSize.value
    })
    items.value = result.items
    total.value = result.total
  } catch (error) {
    loadError.value = errorMessage(error, t('projects.messages.loadFailed'))
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  form.name = ''
  form.acquiredDate = ''
  form.score = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row: any) {
  editingId.value = row.id
  form.name = row.name
  form.acquiredDate = row.acquiredDate
  form.score = row.score ?? ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function onDateChange(value: unknown) {
  form.acquiredDate = typeof value === 'string' ? value : ''
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }

  saving.value = true
  try {
    const payload = {
      name: form.name.trim(),
      acquiredDate: form.acquiredDate,
      score: form.score.trim() || null
    }
    if (editingId.value === null) {
      await qualificationApi.create(payload)
      ElMessage.success(t('qualifications.messages.created'))
    } else {
      await qualificationApi.update(editingId.value, payload)
      ElMessage.success(t('qualifications.messages.updated'))
    }
    dialogVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    saving.value = false
  }
}

async function remove(row: any) {
  try {
    await ElMessageBox.confirm(
      t('qualifications.messages.deleteConfirm', { name: row.name }),
      t('qualifications.messages.deleteTitle'),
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
    await qualificationApi.remove(row.id)
    ElMessage.success(t('qualifications.messages.deleted'))
    if (items.value.length === 1 && page.value > 1) {
      page.value -= 1
    }
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  }
}

function onPageChange(nextPage: number) {
  page.value = nextPage
  load()
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.qualifications')" :subtitle="t('qualifications.subtitle')">
      <template #actions>
        <el-button type="primary" @click="openCreate">
          {{ t('qualifications.create') }}
        </el-button>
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

    <el-card v-loading="loading" shadow="never" class="page-card">
      <el-table :data="items">
        <el-table-column :label="t('qualifications.table.name')" prop="name" min-width="220" />
        <el-table-column :label="t('qualifications.table.acquiredDate')" width="150">
          <template #default="{ row }">{{ formatDate(row.acquiredDate) }}</template>
        </el-table-column>
        <el-table-column :label="t('qualifications.table.score')" width="150">
          <template #default="{ row }">{{ row.score || '—' }}</template>
        </el-table-column>
        <el-table-column :label="t('qualifications.table.actions')" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">
              {{ t('common.edit') }}
            </el-button>
            <el-button link type="danger" @click="remove(row)">
              {{ t('common.delete') }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty :description="t('qualifications.empty')">
            <p class="muted">{{ t('qualifications.emptyHint') }}</p>
            <el-button type="primary" @click="openCreate">
              {{ t('qualifications.create') }}
            </el-button>
          </el-empty>
        </template>
      </el-table>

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

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item :label="t('qualifications.dialog.name')" prop="name">
          <el-input
            v-model="form.name"
            maxlength="100"
            :placeholder="t('qualifications.dialog.namePlaceholder')"
          />
        </el-form-item>
        <el-form-item :label="t('qualifications.dialog.acquiredDate')" prop="acquiredDate">
          <el-date-picker
            :model-value="form.acquiredDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
            @update:model-value="onDateChange"
          />
        </el-form-item>
        <el-form-item :label="t('qualifications.dialog.score')">
          <el-input
            v-model="form.score"
            maxlength="64"
            :placeholder="t('qualifications.dialog.scorePlaceholder')"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">
          {{ t('common.cancel') }}
        </el-button>
        <el-button type="primary" :loading="saving" @click="submit">
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-dialog>
  </section>
</template>

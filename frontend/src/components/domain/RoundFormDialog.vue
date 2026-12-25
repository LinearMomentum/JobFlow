<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { ElMessage } from 'element-plus'
import type { FormInstance, FormRules } from 'element-plus'

import { isInterviewUrl } from '@/utils/interviewLink'
import { projectApi } from '@/api/projects'
import type { Round, RoundPayload } from '@/types/project'
import { errorMessage } from '@/utils/error'

const props = defineProps<{
  modelValue: boolean
  projectId: number
  round?: Round | null
  nextRoundNo: number
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'saved'): void
}>()

const { t } = useI18n()

const formRef = ref<FormInstance>()
const saving = ref(false)

const form = reactive({
  name: '',
  interviewDate: '',
  interviewTime: null as string | null,
  interviewUrl: '',
  plannedDurationMinutes: 60 as number | undefined
})

const isEdit = computed(() => Boolean(props.round))

const rules = computed<FormRules>(() => ({
  name: [
    { required: true, message: t('projects.validation.nameRequired'), trigger: 'blur' }
  ],
  interviewDate: [
    { required: true, message: t('projects.validation.dateRequired'), trigger: 'change' }
  ],
  interviewUrl: [{
    validator: (_, value: string, done) => {
      const url = value.trim()
      done(!url || isInterviewUrl(url) ? undefined : new Error(t('projects.rounds.invalidUrl')))
    },
    trigger: 'blur'
  }],
  plannedDurationMinutes: [
    { required: true, message: t('projects.validation.durationRequired'), trigger: 'change' }
  ]
}))

function resetForm() {
  form.name = props.round?.name
    ?? t('projects.rounds.defaultName', { n: props.nextRoundNo })
  form.interviewDate = props.round?.interviewDate ?? ''
  form.interviewTime = props.round?.interviewTime ?? null
  form.interviewUrl = props.round?.interviewUrl ?? ''
  form.plannedDurationMinutes = props.round?.plannedDurationMinutes ?? 60
  formRef.value?.clearValidate()
}

watch(
  () => props.modelValue,
  (visible) => {
    if (visible) {
      resetForm()
    }
  }
)

watch(
  () => props.round,
  () => {
    if (props.modelValue) {
      resetForm()
    }
  }
)

function onDateChange(value: unknown) {
  form.interviewDate = typeof value === 'string' ? value : ''
}

function onDurationChange(value: number | undefined | null) {
  form.plannedDurationMinutes = value ?? undefined
}

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) {
    return
  }

  const payload: RoundPayload = {
    name: form.name.trim(),
    interviewDate: form.interviewDate,
    interviewTime: form.interviewTime || null,
    interviewUrl: form.interviewUrl.trim() || null,
    plannedDurationMinutes: form.plannedDurationMinutes ?? 60
  }

  saving.value = true
  try {
    if (props.round) {
      await projectApi.updateRound(props.projectId, props.round.id, payload)
      ElMessage.success(t('projects.messages.roundUpdateSuccess'))
    } else {
      await projectApi.createRound(props.projectId, payload)
      ElMessage.success(t('projects.messages.roundCreateSuccess'))
    }
    emit('saved')
    close()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('projects.messages.saveFailed')))
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="isEdit ? t('projects.rounds.editTitle') : t('projects.rounds.createTitle')"
    width="520px"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item :label="t('projects.rounds.name')" prop="name">
        <el-input v-model="form.name" maxlength="50" show-word-limit />
      </el-form-item>
      <el-form-item :label="t('projects.rounds.date')" prop="interviewDate">
        <el-date-picker
          :model-value="form.interviewDate"
          type="date"
          value-format="YYYY-MM-DD"
          style="width: 100%"
          @update:model-value="onDateChange"
        />
      </el-form-item>
      <el-form-item :label="t('projects.rounds.time')" prop="interviewTime">
        <el-time-picker
          v-model="form.interviewTime"
          format="HH:mm"
          value-format="HH:mm"
          placeholder="HH:mm"
          style="width: 100%"
        />
      </el-form-item>
      <el-form-item :label="t('projects.rounds.link')" prop="interviewUrl">
        <el-input v-model="form.interviewUrl" clearable placeholder="https://…" />
      </el-form-item>
      <el-form-item :label="t('projects.rounds.duration')" prop="plannedDurationMinutes">
        <el-input-number
          :model-value="form.plannedDurationMinutes"
          :min="1"
          :max="1440"
          :step="10"
          style="width: 100%"
          @update:model-value="onDurationChange"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="close">{{ t('projects.rounds.cancel') }}</el-button>
      <el-button type="primary" :loading="saving" @click="submit">
        {{ t('projects.rounds.save') }}
      </el-button>
    </template>
  </el-dialog>
</template>

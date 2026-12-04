<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

import PageHeader from '@/components/common/PageHeader.vue'
import { bankApi } from '@/api/bank'
import { isVisibleExamCode, type QuestionBankSummaryItem } from '@/types/bank'
import { errorMessage } from '@/utils/error'

const router = useRouter()
const { t } = useI18n()

const loading = ref(true)
const loadError = ref('')
const items = ref<QuestionBankSummaryItem[]>([])

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const summary = await bankApi.summary()
    items.value = summary.items.filter((item) => isVisibleExamCode(item.examCode))
  } catch (error) {
    loadError.value = errorMessage(error, t('bank.home.loadFailed'))
  } finally {
    loading.value = false
  }
}

function startPractice(examCode: string) {
  router.push({ path: '/bank/practice/setup', query: { exam: examCode } })
}

function openWrongBook(examCode: string) {
  router.push({ path: '/bank/wrong', query: { exam: examCode } })
}

onMounted(load)
</script>

<template>
  <section class="page">
    <PageHeader :title="t('page.bank')" :subtitle="t('bank.subtitle')">
      <template #actions>
        <el-button @click="router.push('/bank/history')">
          {{ t('bank.history.entry') }}
        </el-button>
        <el-button type="primary" @click="router.push('/bank/import')">
          {{ t('bank.import') }}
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

    <div v-else v-loading="loading" class="bank-grid">
      <el-card
        v-for="item in items"
        :key="item.examCode"
        shadow="never"
        class="bank-exam-card"
      >
        <div class="bank-exam-head">
          <div>
            <h3>{{ t(`bank.exam.${item.examCode}`) }}</h3>
            <p class="hint">{{ t(`bank.examCode.${item.examCode}`) }}</p>
          </div>
          <el-tag v-if="item.questionCount === 0" type="info" effect="light">
            {{ t('bank.home.notImported') }}
          </el-tag>
        </div>

        <div class="bank-stat-row">
          <div class="bank-stat">
            <div class="bank-stat-value">{{ item.questionCount }}</div>
            <div class="bank-stat-label">{{ t('bank.home.questionCount') }}</div>
          </div>
          <div class="bank-stat">
            <div class="bank-stat-value">{{ item.wrongCount }}</div>
            <div class="bank-stat-label">{{ t('bank.home.wrongCount') }}</div>
          </div>
        </div>

        <p v-if="item.questionCount === 0" class="hint">
          {{ t('bank.home.noQuestions') }}
        </p>

        <div class="bank-card-actions">
          <el-button
            type="primary"
            :disabled="item.questionCount === 0"
            @click="startPractice(item.examCode)"
          >
            {{ t('bank.home.start') }}
          </el-button>
          <el-button @click="openWrongBook(item.examCode)">
            {{ t('bank.home.wrongBook') }}
          </el-button>
        </div>
      </el-card>
    </div>
  </section>
</template>

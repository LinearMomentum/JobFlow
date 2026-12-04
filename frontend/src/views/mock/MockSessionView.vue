<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import { ElMessage, ElMessageBox } from 'element-plus'

import PageHeader from '@/components/common/PageHeader.vue'
import { aiApi } from '@/api/ai'
import { mockApi } from '@/api/mock'
import type { AiConfig } from '@/types/ai'
import type { MockMessage, MockSessionDetail } from '@/types/mock'
import { formatDateTime } from '@/utils/date'
import { errorMessage } from '@/utils/error'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()

const sessionId = computed(() => Number(route.params.id))
const loading = ref(true)
const loadError = ref('')
const detail = ref<MockSessionDetail | null>(null)
const aiConfig = ref<AiConfig | null>(null)

const input = ref('')
const sending = ref(false)
const generating = ref(false)
const ending = ref(false)
const questionError = ref('')
const chatRef = ref<HTMLElement | null>(null)

const messages = computed<MockMessage[]>(() => detail.value?.messages ?? [])
const lastMessage = computed<MockMessage | null>(
  () => messages.value.length ? messages.value[messages.value.length - 1] : null
)
const answeredCount = computed(
  () => messages.value.filter((m) => m.messageType === 'answer').length
)
const aiConfigured = computed(() => aiConfig.value?.configured === true)
const canSend = computed(
  () =>
    detail.value?.status === 'in_progress'
    && lastMessage.value?.messageType === 'question'
    && !sending.value
    && !generating.value
    && input.value.trim() !== ''
)

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const [data, config] = await Promise.all([
      mockApi.get(sessionId.value),
      aiApi.getConfig().catch(() => null)
    ])
    aiConfig.value = config
    if (data.status === 'ended') {
      await router.replace(`/mock/${sessionId.value}/result`)
      return
    }
    detail.value = data
    if (data.messages.length === 0
      || data.messages[data.messages.length - 1].messageType === 'answer') {
      await generateQuestion()
    }
    await scrollToBottom()
  } catch (error) {
    loadError.value = errorMessage(error, t('mock.messages.loadFailed'))
    detail.value = null
  } finally {
    loading.value = false
  }
}

async function generateQuestion() {
  if (generating.value || detail.value?.status !== 'in_progress') {
    return
  }
  generating.value = true
  questionError.value = ''
  try {
    const question = await mockApi.generateQuestion(sessionId.value)
    detail.value?.messages.push(question)
    await scrollToBottom()
  } catch (error) {
    questionError.value = errorMessage(error, t('mock.session.questionFailed'))
  } finally {
    generating.value = false
  }
}

async function sendAnswer() {
  if (!canSend.value) {
    return
  }
  const answerText = input.value.trim()
  sending.value = true
  questionError.value = ''
  try {
    const saved = await mockApi.saveAnswer(sessionId.value, answerText)
    detail.value?.messages.push(saved)
    input.value = ''
    await scrollToBottom()
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.session.answerFailed')))
    sending.value = false
    return
  }
  sending.value = false
  await generateQuestion()
}

async function endSession() {
  try {
    await ElMessageBox.confirm(
      t('mock.session.endConfirm'),
      t('mock.session.endConfirmTitle'),
      {
        type: 'warning',
        confirmButtonText: t('common.confirm'),
        cancelButtonText: t('common.cancel')
      }
    )
  } catch {
    return
  }
  ending.value = true
  try {
    await mockApi.end(sessionId.value)
    await router.push(`/mock/${sessionId.value}/result`)
  } catch (error) {
    ElMessage.error(errorMessage(error, t('mock.session.endFailed')))
  } finally {
    ending.value = false
  }
}

async function scrollToBottom() {
  await nextTick()
  if (chatRef.value) {
    chatRef.value.scrollTop = chatRef.value.scrollHeight
  }
}

onBeforeRouteLeave(async () => {
  if (!input.value.trim() || detail.value?.status !== 'in_progress') {
    return true
  }
  try {
    await ElMessageBox.confirm(
      t('mock.session.unsavedConfirm'),
      t('common.confirm'),
      {
        type: 'warning',
        confirmButtonText: t('mock.messages.leave'),
        cancelButtonText: t('mock.messages.stay')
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
    <PageHeader :title="t('page.mockSession')" :subtitle="t('mock.session.subtitle')">
      <template #actions>
        <el-button @click="router.push('/mock')">{{ t('mock.session.back') }}</el-button>
        <el-button
          type="danger"
          plain
          :loading="ending"
          :disabled="detail?.status !== 'in_progress' || generating || sending"
          @click="endSession"
        >
          {{ ending ? t('mock.session.ending') : t('mock.session.end') }}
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

    <div v-else-if="loading && !detail" v-loading="loading" class="detail-loading" />

    <template v-else-if="detail">
      <el-alert
        v-if="!aiConfigured"
        type="warning"
        show-icon
        :closable="false"
      >
        <template #default>
          <span>{{ t('mock.session.aiUnavailable') }}</span>
          <el-button link type="primary" @click="router.push('/settings/ai')">
            {{ t('mock.prerequisites.goSettings') }}
          </el-button>
        </template>
      </el-alert>

      <el-card shadow="never" class="page-card mock-summary">
        <div class="mock-summary-row">
          <el-tag type="warning" effect="light">
            {{ t(`mock.sessionStatus.${detail.status}`) }}
          </el-tag>
          <span class="muted">{{ t('mock.session.startedAt', { time: formatDateTime(detail.startedAt) }) }}</span>
          <span class="mock-progress">{{ t('mock.session.answered', { n: answeredCount }) }}</span>
        </div>
      </el-card>

      <el-card shadow="never" class="page-card mock-chat-card">
        <div ref="chatRef" class="mock-chat">
          <template v-if="messages.length">
            <div
              v-for="message in messages"
              :key="message.id"
              class="mock-message"
              :class="message.messageType === 'question' ? 'ai' : 'user'"
            >
              <div class="mock-avatar">
                {{ message.messageType === 'question' ? 'AI' : t('mock.session.you') }}
              </div>
              <div class="mock-bubble">
                <div class="pre-wrap">{{ message.content }}</div>
                <div
                  v-if="message.translatedText"
                  class="mock-translated pre-wrap"
                >
                  {{ message.translatedText }}
                </div>
              </div>
            </div>
          </template>

          <div v-else-if="generating" class="mock-preparing">
            <span class="mock-pulse" />
            <span>{{ t('mock.session.preparing') }}</span>
          </div>
          <el-empty v-else :description="t('mock.session.empty')" />
        </div>

        <el-alert
          v-if="questionError"
          type="error"
          show-icon
          :closable="false"
          class="mt-12"
        >
          <template #default>
            <span>{{ questionError }}</span>
            <el-button
              link
              type="primary"
              :disabled="generating"
              @click="generateQuestion"
            >
              {{ t('mock.session.retryQuestion') }}
            </el-button>
          </template>
        </el-alert>

        <div v-if="generating" class="mock-generating">
          <span class="mock-pulse" />
          <span>{{ t('mock.session.generatingQuestion') }}</span>
        </div>

        <div class="mock-input-area">
          <el-input
            v-model="input"
            type="textarea"
            :rows="3"
            maxlength="20000"
            show-word-limit
            :placeholder="t('mock.session.inputPlaceholder')"
            :disabled="detail.status !== 'in_progress' || generating || sending
              || lastMessage?.messageType !== 'question'"
            @keydown.ctrl.enter="sendAnswer"
          />
          <div class="mock-input-actions">
            <span class="hint">{{ t('mock.session.inputHint') }}</span>
            <el-button
              type="primary"
              :loading="sending"
              :disabled="!canSend"
              @click="sendAnswer"
            >
              {{ sending ? t('mock.session.sending') : t('mock.session.send') }}
            </el-button>
          </div>
        </div>
      </el-card>
    </template>
  </section>
</template>

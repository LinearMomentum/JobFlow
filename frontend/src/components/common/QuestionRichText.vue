<script setup lang="ts">
import { computed } from 'vue'

import MathText from '@/components/common/MathText.vue'

interface TextPart {
  type: 'text'
  text: string
}

interface ImagePart {
  type: 'image'
  url: string
  index: number
}

type Part = TextPart | ImagePart

const props = defineProps<{
  text: string
  imageUrls?: string[]
}>()

const parts = computed<Part[]>(() => {
  const result: Part[] = []
  const urls = props.imageUrls ?? []
  const text = props.text ?? ''
  const figurePattern = /\{\{fig:(\d+)\}\}/g
  let lastIndex = 0
  let hasPlaceholder = false
  let match: RegExpExecArray | null

  while ((match = figurePattern.exec(text)) !== null) {
    hasPlaceholder = true
    if (match.index > lastIndex) {
      result.push({ type: 'text', text: text.slice(lastIndex, match.index) })
    }
    const imageIndex = Number(match[1])
    const url = urls[imageIndex]
    if (url) {
      result.push({ type: 'image', url, index: imageIndex })
    } else {
      result.push({ type: 'text', text: match[0] })
    }
    lastIndex = match.index + match[0].length
  }
  if (lastIndex < text.length) {
    result.push({ type: 'text', text: text.slice(lastIndex) })
  }

  if (!hasPlaceholder) {
    urls.forEach((url, index) => {
      if (url) {
        result.push({ type: 'image', url, index })
      }
    })
  }
  return result
})
</script>

<template>
  <template v-for="(part, index) in parts" :key="index">
    <MathText v-if="part.type === 'text'" :text="part.text" />
    <a
      v-else
      :href="part.url"
      class="question-image-link"
      target="_blank"
      rel="noopener noreferrer"
      @click.stop
    >
      <img
        :src="part.url"
        class="question-image"
        loading="lazy"
        :alt="`figure ${part.index + 1}`"
      />
    </a>
  </template>
</template>

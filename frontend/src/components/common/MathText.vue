<script setup lang="ts">
import { nextTick, onMounted, ref, watch } from 'vue'
import renderMathInElement from 'katex/contrib/auto-render'
import 'katex/dist/katex.min.css'

const props = defineProps<{
  text?: string
}>()

const element = ref<HTMLElement | null>(null)

function render() {
  if (!element.value) {
    return
  }
  element.value.textContent = props.text ?? ''
  if (!element.value.textContent) {
    return
  }
  renderMathInElement(element.value, {
    delimiters: [
      { left: '$$', right: '$$', display: true },
      { left: '\\[', right: '\\]', display: true },
      { left: '$', right: '$', display: false },
      { left: '\\(', right: '\\)', display: false }
    ],
    throwOnError: false,
    strict: false
  })
}

onMounted(render)
watch(
  () => props.text,
  () => nextTick(render)
)
</script>

<template>
  <span ref="element" class="math-text pre-wrap"></span>
</template>

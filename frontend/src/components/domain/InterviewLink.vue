<script setup lang="ts">
import { isInterviewUrl } from '@/utils/interviewLink'

defineProps<{ url?: string | null }>()
</script>

<template>
  <el-link
    v-if="url && isInterviewUrl(url)"
    :href="url"
    type="primary"
    target="_blank"
    rel="noopener noreferrer"
    @click.stop
  ><span class="interview-url">{{ url }}</span></el-link>
  <span v-else class="muted">—</span>
</template>

<style scoped>
.interview-url {
  white-space: normal;
  overflow-wrap: anywhere;
  text-align: left;
}
</style>

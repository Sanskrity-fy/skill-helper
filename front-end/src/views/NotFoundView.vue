<template>
  <div class="card" style="max-width: 560px; margin: 40px auto; text-align: center">
    <div style="font-size: 40px">🧭</div>
    <h2 class="card__title" style="margin-top: 10px">页面不存在</h2>
    <p class="card__desc" style="margin-top: 8px">
      路径 <code>{{ route.fullPath }}</code> 没有对应的页面。
    </p>
    <div class="row" style="justify-content: center; margin-top: 16px">
      <RouterLink to="/dashboard" class="btn btn--ghost">返回工作台</RouterLink>
    </div>
  </div>
</template>

<script setup>
import { RouterLink, useRoute } from 'vue-router'

const route = useRoute()
</script>

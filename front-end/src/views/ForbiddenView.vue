<template>
  <div class="card" style="max-width: 620px; margin: 40px auto; text-align: center">
    <div style="font-size: 40px">🔒</div>
    <h2 class="card__title" style="margin-top: 10px">没有访问权限</h2>
    <p class="card__desc" style="margin-top: 8px">
      当前账号缺少访问该功能所需的
      <code v-if="need">{{ need }}</code>
      <span v-else>权限</span>。
    </p>
    <div class="alert alert--info" style="text-align: left; margin: 18px 0">
      前端隐藏菜单只是体验优化，真正的拦截在服务端的
      <code>@RequiresPermission</code> + <code>AuthInterceptor</code> 里。
      要开通权限：让管理员在「角色与权限」给对应角色勾选权限码，
      再到「用户管理」把你的账号绑定到该角色，然后<b>重新登录</b>（权限码在登录时下发）。
    </div>
    <div class="row" style="justify-content: center">
      <RouterLink to="/dashboard" class="btn btn--ghost">返回工作台</RouterLink>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

const route = useRoute()
const need = computed(() => (typeof route.query.need === 'string' ? route.query.need : ''))
</script>

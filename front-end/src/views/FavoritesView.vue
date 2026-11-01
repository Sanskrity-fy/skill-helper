<template>
  <div class="stack">
    <section class="card">
      <div class="card__head">
        <div>
          <h2 class="card__title">我的收藏</h2>
          <p class="card__desc">
            对应 GET /service/favorite/page。失效的收藏（技能下架/删除）不会消失，
            而是灰显并给出原因 —— 用 INNER JOIN 把它们藏掉的话，翻页总数也会跟着对不上
          </p>
        </div>
        <button class="btn btn--ghost btn--sm" :disabled="loading" @click="load">
          {{ loading ? '刷新中…' : '刷新' }}
        </button>
      </div>

      <div v-if="loading" class="loading">加载中…</div>
      <div v-else-if="!rows.length" class="empty">
        还没有收藏。去<RouterLink to="/market">技能市场</RouterLink>逛逛，点技能详情页的「♡ 收藏」。
      </div>
      <div v-else class="market-grid">
        <article
          v-for="row in rows"
          :key="row.skillId"
          class="fav-card"
          :class="{ 'fav-card--invalid': row.invalid }"
        >
          <div class="fav-card__cover">
            <img v-if="row.coverImg" :src="row.coverImg" :alt="row.skillTitle" />
            <span v-else class="fav-card__cover-empty">无封面</span>
            <span v-if="row.invalid" class="fav-card__badge">已失效</span>
          </div>

          <div class="fav-card__body">
            <h3 class="fav-card__title">{{ row.skillTitle || '（技能已删除）' }}</h3>
            <div class="row" style="justify-content: space-between; gap: 8px">
              <span style="color: var(--danger); font-weight: 700">{{ formatPrice(row.price) }}</span>
              <span class="cell-mute" style="font-size: 12px">
                收藏于 {{ formatDateTime(row.favoriteTime) }}
              </span>
            </div>
            <p v-if="row.invalid" class="cell-mute" style="font-size: 12px; margin: 4px 0 0">
              {{ row.invalidReason || '该技能暂不可下单' }}
            </p>
          </div>

          <footer class="fav-card__foot">
            <RouterLink
              v-if="!row.invalid"
              :to="`/skill/${row.skillId}`"
              class="btn btn--sm"
            >
              查看详情
            </RouterLink>
            <span v-else class="cell-mute" style="font-size: 12px">暂不可查看</span>
            <button class="btn--link btn--link-danger" @click="remove(row)">取消收藏</button>
          </footer>
        </article>
      </div>

      <PaginationBar
        :page-num="pageNum"
        :page-size="pageSize"
        :total="total"
        :size-options="[12, 24, 48]"
        @change="onPageChange"
      />
    </section>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import PaginationBar from '../components/PaginationBar.vue'
import { pageFavorites, removeFavorite } from '../api/favorite'
import { formatDateTime, formatPrice } from '../utils/format'
import { toast, toastError } from '../utils/toast'

const rows = ref([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(12)

async function load() {
  loading.value = true
  try {
    const data = await pageFavorites({ pageNum: pageNum.value, pageSize: pageSize.value })
    rows.value = data?.records ?? []
    total.value = Number(data?.total ?? 0)
  } catch (e) {
    rows.value = []
    total.value = 0
    toastError(e, '收藏列表加载失败')
  } finally {
    loading.value = false
  }
}

function onPageChange(page, size) {
  pageNum.value = page
  if (size) pageSize.value = size
  load()
}

/**
 * 取消收藏。
 *
 * 这里不做乐观更新：取消后这张卡片会从列表消失并触发重新分页，
 * 先删 UI 再回滚反而会闪一下。
 * 后端 remove 是幂等的，重复点也不会出错。
 */
async function remove(row) {
  try {
    await removeFavorite(row.skillId)
    toast.success('已取消收藏')
    // 删掉最后一条且不在第一页时回退一页，避免停在空页
    if (rows.value.length === 1 && pageNum.value > 1) pageNum.value -= 1
    load()
  } catch (e) {
    toastError(e, '取消收藏失败')
  }
}

onMounted(load)
</script>

<style scoped>
.market-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 16px;
}

.fav-card {
  border: 1px solid var(--line);
  border-radius: 14px;
  background: #fff;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: box-shadow 0.15s, border-color 0.15s;
}

.fav-card:hover {
  box-shadow: var(--shadow-md);
  border-color: #cfdaf6;
}

.fav-card--invalid {
  opacity: 0.72;
  background: #fafbfc;
}

.fav-card__cover {
  position: relative;
  height: 130px;
  background: linear-gradient(135deg, #eef3ff, #f7f9ff);
  display: grid;
  place-items: center;
  overflow: hidden;
}

.fav-card__cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.fav-card__cover-empty {
  color: var(--ink-mute);
  font-size: 12px;
}

.fav-card__badge {
  position: absolute;
  top: 8px;
  right: 8px;
  padding: 1px 8px;
  border-radius: 999px;
  background: rgba(16, 23, 40, 0.72);
  color: #fff;
  font-size: 11px;
}

.fav-card__body {
  padding: 10px 14px 6px;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.fav-card__title {
  font-size: 14px;
  line-height: 1.4;
  margin: 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.fav-card__foot {
  padding: 9px 14px;
  border-top: 1px dashed var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
</style>

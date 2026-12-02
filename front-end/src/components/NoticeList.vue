<template>
  <div class="notice-list">
    <p v-if="!notices.length" class="empty">{{ emptyText }}</p>
    <article v-for="n in notices" :key="n.id" class="notice-item">
      <header class="notice-item__head">
        <span class="tag" :class="`tag--${noticeTypeMeta(n.noticeType).tone}`">
          {{ n.noticeTypeLabel || noticeTypeMeta(n.noticeType).label }}
        </span>
        <b class="notice-item__title">{{ n.title }}</b>
        <span v-if="showRead && n.readFlag === false" class="notice-item__unread">未读</span>
        <time class="notice-item__time">{{ formatDateTime(n.publishTime) }}</time>
      </header>
      <p class="notice-item__content">{{ n.content }}</p>
    </article>
  </div>
</template>

<script setup>
import { formatDateTime } from '../utils/format'
import { noticeTypeMeta } from '../utils/constants'

/**
 * 公告列表（弹窗与「历史公告」共用一个渲染）。
 *
 * 抽出来的原因：登录后的弹窗和「查看历史公告」显示的是同一批数据结构，
 * 只是数据来源不同（一个取未读、一个分页取全部）。写两份的话，
 * 「日期格式」「类型标签」这种小地方迟早不一致。
 *
 * 正文用 white-space: pre-wrap 渲染纯文本，不用 v-html：
 *   公告正文是管理员输入的富文本意图，但本项目没有富文本编辑器，
 *   直接注入 HTML 只会多一个 XSS 口子。pre-wrap 能保留换行，够用且安全。
 */
defineProps({
  notices: { type: Array, default: () => [] },
  emptyText: { type: String, default: '暂无公告' },
  /** 是否显示「未读」标记（历史列表用） */
  showRead: { type: Boolean, default: false }
})
</script>

<style scoped>
.notice-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.notice-item {
  border: 1px solid var(--line);
  border-radius: 0;
  padding: 12px 14px;
  background: var(--panel);
}

.notice-item__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--line);
}

.notice-item__title {
  font-size: 14px;
  color: var(--ink);
}

/* 未读标记：左侧一小段竖线 + 文字，比塞一个圆点更容易被注意到 */
.notice-item__unread {
  padding: 0 5px;
  border-left: 2px solid var(--danger);
  color: var(--danger);
  font-size: 11.5px;
  line-height: 1.2;
}

.notice-item__time {
  margin-left: auto;
  font-size: 12px;
  color: var(--ink-mute);
  white-space: nowrap;
}

.notice-item__content {
  margin: 0;
  font-size: 13px;
  line-height: 1.75;
  color: var(--ink-soft);
  white-space: pre-wrap;
  word-break: break-word;
  /* 单条公告最长也就几百字，给个上限避免超长公告把弹窗撑到屏幕外 */
  max-height: 260px;
  overflow-y: auto;
}
</style>

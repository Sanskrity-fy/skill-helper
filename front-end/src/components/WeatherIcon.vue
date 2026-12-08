<template>
  <!--
    天气图标：一套 24x24 的线稿图标，按天气类型切换。
    单独抽组件是因为实况、未来 3 天、弹层头部都要用同一套图标，
    内联在 WeatherWidget 里会重复三份。
    颜色刻意保留一点语义色（太阳暖黄、雨云偏蓝），这是「天气预报」最直观的特征，
    完全灰黑反而看不出是天气。
  -->
  <svg
    class="wx-icon"
    :class="`wx-icon--${name}`"
    viewBox="0 0 24 24"
    width="24"
    height="24"
    fill="none"
    aria-hidden="true"
  >
    <!-- 晴：太阳 -->
    <g v-if="name === 'sun'" class="wx-sun">
      <circle cx="12" cy="12" r="4.1" fill="currentColor" />
      <g stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
        <line x1="12" y1="2.6" x2="12" y2="4.7" />
        <line x1="12" y1="19.3" x2="12" y2="21.4" />
        <line x1="2.6" y1="12" x2="4.7" y2="12" />
        <line x1="19.3" y1="12" x2="21.4" y2="12" />
        <line x1="5.4" y1="5.4" x2="6.9" y2="6.9" />
        <line x1="17.1" y1="17.1" x2="18.6" y2="18.6" />
        <line x1="18.6" y1="5.4" x2="17.1" y2="6.9" />
        <line x1="6.9" y1="17.1" x2="5.4" y2="18.6" />
      </g>
    </g>

    <!-- 夜间晴：月亮 -->
    <path
      v-else-if="name === 'moon'"
      class="wx-moon"
      d="M20.1 14.6A8.6 8.6 0 0 1 9.4 3.9a8.6 8.6 0 1 0 10.7 10.7z"
      fill="currentColor"
    />

    <!-- 晴间多云 / 多云：小太阳 + 云 -->
    <g v-else-if="name === 'partly'" class="wx-partly">
      <g class="wx-sun">
        <circle cx="8.4" cy="8" r="3" fill="currentColor" />
        <g stroke="currentColor" stroke-width="1.4" stroke-linecap="round">
          <line x1="8.4" y1="2.5" x2="8.4" y2="3.8" />
          <line x1="8.4" y1="12.2" x2="8.4" y2="13.5" />
          <line x1="2.9" y1="8" x2="4.2" y2="8" />
          <line x1="12.6" y1="8" x2="13.9" y2="8" />
          <line x1="4.5" y1="4.1" x2="5.4" y2="5" />
          <line x1="11.4" y1="11" x2="12.3" y2="11.9" />
        </g>
      </g>
      <path
        class="wx-cloud"
        d="M9.4 19.4h8.3a2.8 2.8 0 0 0 .2-5.6 4.2 4.2 0 0 0-8.1-1 3.3 3.3 0 0 0-.4 6.6z"
        stroke="currentColor"
        stroke-width="1.5"
        stroke-linejoin="round"
      />
    </g>

    <!-- 夜间多云 -->
    <g v-else-if="name === 'partly-night'" class="wx-partly-night">
      <path
        class="wx-moon"
        d="M12.7 9.6A5.4 5.4 0 0 1 6 3.4a5.4 5.4 0 1 0 6.7 6.2z"
        fill="currentColor"
        opacity="0.85"
      />
      <path
        class="wx-cloud"
        d="M9.4 19.4h8.3a2.8 2.8 0 0 0 .2-5.6 4.2 4.2 0 0 0-8.1-1 3.3 3.3 0 0 0-.4 6.6z"
        stroke="currentColor"
        stroke-width="1.5"
        stroke-linejoin="round"
      />
    </g>

    <!-- 阴 / 雾 -->
    <g v-else-if="name === 'cloud' || name === 'fog'" class="wx-cloudy">
      <path
        class="wx-cloud"
        d="M6.8 16.2h10.4a3.2 3.2 0 0 0 .2-6.4 4.8 4.8 0 0 0-9.2-1.1 3.7 3.7 0 0 0-1.4 7.5z"
        stroke="currentColor"
        stroke-width="1.6"
        stroke-linejoin="round"
      />
      <g v-if="name === 'fog'" stroke="currentColor" stroke-width="1.5" stroke-linecap="round">
        <line x1="7.5" y1="19.2" x2="16.5" y2="19.2" />
        <line x1="9.5" y1="21.4" x2="14.5" y2="21.4" />
      </g>
    </g>

    <!-- 毛毛雨 / 雨 / 阵雨 -->
    <g v-else-if="name === 'drizzle' || name === 'rain'" class="wx-rainy">
      <path
        class="wx-cloud"
        d="M6.8 14.6h10.4a3.2 3.2 0 0 0 .2-6.4 4.8 4.8 0 0 0-9.2-1.1 3.7 3.7 0 0 0-1.4 7.5z"
        stroke="currentColor"
        stroke-width="1.6"
        stroke-linejoin="round"
      />
      <g stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
        <line x1="9.2" y1="17.2" x2="8.6" y2="19.2" />
        <line x1="12.2" y1="17.2" x2="11.6" y2="20.6" />
        <line x1="15.2" y1="17.2" x2="14.6" y2="19.2" />
      </g>
    </g>

    <!-- 雪 -->
    <g v-else-if="name === 'snow'" class="wx-snowy">
      <path
        class="wx-cloud"
        d="M6.8 14.6h10.4a3.2 3.2 0 0 0 .2-6.4 4.8 4.8 0 0 0-9.2-1.1 3.7 3.7 0 0 0-1.4 7.5z"
        stroke="currentColor"
        stroke-width="1.6"
        stroke-linejoin="round"
      />
      <g fill="currentColor">
        <circle cx="9" cy="18.4" r="1" />
        <circle cx="12" cy="20.6" r="1" />
        <circle cx="15" cy="18.4" r="1" />
      </g>
    </g>

    <!-- 雷阵雨 -->
    <g v-else class="wx-thunder">
      <path
        class="wx-cloud"
        d="M6.8 14.2h10.4a3.2 3.2 0 0 0 .2-6.4 4.8 4.8 0 0 0-9.2-1.1 3.7 3.7 0 0 0-1.4 7.5z"
        stroke="currentColor"
        stroke-width="1.6"
        stroke-linejoin="round"
      />
      <path d="M12.8 16.2l-2.6 4.4h2.2l-1.1 3.2 3.9-4.9h-2.2l1.2-2.7z" fill="currentColor" />
    </g>
  </svg>
</template>

<script setup>
/**
 * name 取值：sun / moon / partly / partly-night / cloud / fog /
 *           drizzle / rain / snow / thunder
 */
defineProps({
  name: { type: String, default: 'cloud' }
})
</script>

<style scoped>
.wx-icon {
  display: block;
  flex: 0 0 auto;
}

/* 语义色：只在这套图标里出现，不影响全局强调色 */
.wx-icon--sun,
.wx-icon--partly {
  color: #d79a2b;
}

.wx-icon--moon,
.wx-icon--partly-night {
  color: #6b7ba8;
}

.wx-icon--cloud {
  color: #8b95a3;
}

.wx-icon--fog {
  color: #79838f;
}

.wx-icon--drizzle,
.wx-icon--rain {
  color: #4b7fd0;
}

.wx-icon--snow {
  color: #7fa3c4;
}

.wx-icon--thunder {
  color: #7d6bd0;
}

/* 云朵统一用中性灰，避免在小尺寸下和雨滴/太阳抢色 */
.wx-cloud {
  color: #8b95a3;
}
</style>

<template>
  <div class="table-wrap">
    <table class="data-table contract-table mobile-list" :class="{ compact }">
      <thead>
        <tr>
          <th>合同编号</th>
          <th>合同名称</th>
          <th>相对方</th>
          <th v-if="!compact">部门</th>
          <th>金额</th>
          <th>{{ compact ? '风险' : '风险等级' }}</th>
          <th>状态</th>
          <th v-if="!compact">更新时间</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="c in rows" :key="c.id" class="clickable" @click="$router.push('/contracts/' + c.id)">
          <td>
            <router-link :to="'/contracts/' + c.id" @click.stop>{{ c.contractNo }}</router-link>
          </td>
          <td class="clip" :title="c.title">{{ c.title }}</td>
          <td class="clip" :title="c.partyName">{{ c.partyName || '—' }}</td>
          <td v-if="!compact">{{ c.deptName }}</td>
          <td>{{ yuan(c.amount) }}</td>
          <td>
            <span class="pill" :class="c.riskLevel">{{ riskText(c.riskLevel) }}</span>
          </td>
          <td>
            {{ labelOf(CONTRACT_STATUS, c.status)
            }}<span v-if="c.performanceAbnormal" class="hot"> · 异常</span>
          </td>
          <td v-if="!compact" :title="c.updatedAt">{{ (c.updatedAt || c.createdAt)?.slice(0, 10) }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
<script setup>
import { CONTRACT_STATUS, labelOf, yuan, riskText } from '../constants'
defineProps({ rows: Array, compact: Boolean })
</script>
<style scoped>
.compact td:last-child {
  padding-right: 4px;
}
.compact td.clip {
  max-width: clamp(86px, 10vw, 240px);
}
.compact tr:last-child td {
  border-bottom: none;
}
.compact :is(th, td) {
  padding-inline: 8px;
}
@media (max-width: 650px) {
  .contract-table tbody tr {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .contract-table td:nth-child(2) {
    grid-column: 1;
    grid-row: 2;
    font-weight: 600;
  }
  .contract-table td:nth-child(3) {
    grid-column: 1;
    grid-row: 3;
    color: var(--text-muted);
  }
  .contract-table:not(.compact) td:nth-child(n + 5),
  .compact td:nth-child(n + 4) {
    text-align: right;
  }
  .contract-table td:first-child {
    grid-column: 1;
    grid-row: 1;
  }
  .contract-table:not(.compact) td:nth-child(4) {
    grid-column: 1;
    grid-row: 4;
    color: var(--text-muted);
  }
  .contract-table:not(.compact) td:nth-child(5),
  .compact td:nth-child(4) {
    grid-column: 2;
    grid-row: 2;
  }
  .contract-table:not(.compact) td:nth-child(6),
  .compact td:nth-child(5) {
    grid-column: 2;
    grid-row: 1;
  }
  .contract-table:not(.compact) td:nth-child(7),
  .compact td:nth-child(6) {
    grid-column: 2;
    grid-row: 3;
  }
  .contract-table td:nth-child(8) {
    grid-column: 2;
    grid-row: 4;
    color: var(--text-muted);
  }
}
</style>

<template>
  <div class="home-placeholder">商品列表占位区（后续切片填充筛选条与商品列表）</div>
</template>

<style scoped>
.home-placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 360px;
  border: 1px dashed #dcdfe6;
  border-radius: 8px;
  background: #fafafa;
  font-size: 14px;
  color: #909399;
}

@media (max-width: 767px) {
  .home-placeholder {
    min-height: 240px;
    font-size: 13px;
  }
}
</style>

<template>
  <div>
    <div class="notice-box">
      选择模板后填写要素即可生成草稿；也可以直接粘贴合同正文。保存草稿后进入合同详情，在详情页提交预审（提交时由系统执行要素校验）。
    </div>
    <ContractForm mode="create" @saved="onSaved" @cancel="onCancel" />
  </div>
</template>

<script setup>
import { useRouter } from 'vue-router'
import ContractForm from '../components/ContractForm.vue'

const router = useRouter()

function onSaved(detail) {
  const id = detail && detail.contract ? detail.contract.id : null
  if (id) {
    router.push('/contracts/' + id)
  } else {
    router.push('/contracts')
  }
}

function onCancel() {
  router.push('/contracts')
}
</script>

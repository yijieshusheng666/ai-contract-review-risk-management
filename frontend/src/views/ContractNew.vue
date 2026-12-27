<template>
  <ContractForm
    mode="create"
    :preset="String($route.query.templateId || '')"
    @saved="onSaved"
    @cancel="onCancel"
  />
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

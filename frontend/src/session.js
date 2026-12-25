import { reactive } from 'vue'

const TOKEN_KEY = 'aiclm.accessToken'
const USER_KEY = 'aiclm.user'

function readUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
  } catch (e) {
    return null
  }
}

export const session = reactive({
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: readUser()
})

export function saveSession(token, user) {
  session.token = token || ''
  session.user = user || null
  if (session.token) {
    localStorage.setItem(TOKEN_KEY, session.token)
  } else {
    localStorage.removeItem(TOKEN_KEY)
  }
  if (session.user) {
    localStorage.setItem(USER_KEY, JSON.stringify(session.user))
  } else {
    localStorage.removeItem(USER_KEY)
  }
}

export function clearSession() {
  saveSession('', null)
}

export function hasPerm(perm) {
  const perms = session.user && session.user.permissions
  return Array.isArray(perms) ? perms.includes(perm) : false
}

export function hasAnyPerm(perms) {
  return Array.isArray(perms) && perms.some(hasPerm)
}

export function hasRole(role) {
  const roles = session.user && session.user.roles
  return Array.isArray(roles) ? roles.includes(role) : false
}

export function hasAnyRole(roles) {
  return Array.isArray(roles) && roles.some(hasRole)
}

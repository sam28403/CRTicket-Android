// Native Navigation owns the UI stack; the web router mirrors data-page locations.
export function createNativeRouteReporter({ readPosition, report }) {
  let position = readPosition()
  return route => {
    const nextPosition = readPosition()
    const replaced = typeof position === 'number' && nextPosition === position
    position = nextPosition
    report(route, replaced)
  }
}

export function createNativeRouteSync({
  router,
  acknowledge,
  readBack = () => globalThis.window?.history.state?.back,
}) {
  let pending = Promise.resolve()

  async function sync(route, back) {
    await router.isReady()
    const current = router.currentRoute.value.fullPath || router.currentRoute.value.path
    if (current === route) {
      acknowledge(route)
      return
    }
    if (!back) return router.push(route)
    const previous = String(readBack() || '')
    if (previous !== route) return router.replace(route)

    // Vue Router's back() returns before the browser dispatches popstate.
    await new Promise((resolve, reject) => {
      const matches = to => to.fullPath === route || to.redirectedFrom?.fullPath === route
      const removeAfterEach = router.afterEach(to => {
        if (!matches(to)) return
        cleanup()
        resolve()
      })
      const removeError = router.onError((error, to) => {
        if (!matches(to)) return
        cleanup()
        reject(error)
      })
      function cleanup() {
        removeAfterEach()
        removeError()
      }
      try {
        router.back()
      } catch (error) {
        cleanup()
        reject(error)
      }
    })
  }

  return (route, back) => {
    const result = pending.then(() => sync(route, back))
    pending = result.catch(() => {})
    return result
  }
}

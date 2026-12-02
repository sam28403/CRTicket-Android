import { configuration } from '../android/platform.js'

const locale = configuration.locale || globalThis.window?.navigator?.language || 'zh-CN'
const chinese = /^zh(?:-|$)/i.test(locale)
const traditional = /^zh-(?:hant|tw|hk|mo)(?:-|$)/i.test(locale)

export const internationalText = configuration.internationalText ?? {
  reference: traditional ? '國際聯運參考時刻表' : chinese ? '国际联运参考时刻表' : 'International reference timetable',
  hanoi: traditional ? '河內時間' : chinese ? '河内时间' : 'Hanoi time',
  pyongyang: traditional ? '平壤時間' : chinese ? '平壤时间' : 'Pyongyang time',
}

import { defaultTheme } from 'vuepress'

module.exports = {
  lang: 'zh-CN',
  title: 'Hybrid Navigation',
  description: 'hybrid-navigation 文档',
  base: '/rn/hybrid-navigation/',
  theme: defaultTheme({
    home: '/',
    lastUpdatedText: '上次更新',
    contributors: false,
    repo: 'https://github.com/listenzz/hybrid-navigation',
    editLink: false,
    docsBranch: 'master',
    navbar: [
      { text: '使用指南', link: '/' },
      { text: '示例应用', link: '/example.html' },
      { text: 'React Native 开发指南', link: 'https://todoit.tech/' },
    ],
    sidebarDepth: 2,
    sidebar: [
      {
        text: '开始接入',
        children: ['/', '/integration-react', '/integration-native', '/host-setup', '/example'],
      },
      {
        text: '导航与页面',
        children: ['/navigation', '/pass-and-return-value', '/lifecycle', '/style', '/deeplink'],
      },
      {
        text: '调试与升级',
        children: ['/qa', '/migration-v5'],
      },
    ],
  }),

  markdown: {
    code: {
      lineNumbers: false
    },
    headers: {
      level: [2, 3, 4]
    }
  },
}

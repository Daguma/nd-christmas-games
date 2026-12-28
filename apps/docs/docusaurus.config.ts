import {themes as prismThemes} from 'prism-react-renderer';
import type {Config} from '@docusaurus/types';
import type * as Preset from '@docusaurus/preset-classic';

const config: Config = {
  title: 'Christmas Games',
  tagline: 'Family minigames for every device',
  favicon: 'img/favicon.ico',

  future: {
    v4: true,
  },

  url: 'https://daguma.github.io',
  baseUrl: '/nd-christmas-games/',
  organizationName: 'Daguma',
  projectName: 'nd-christmas-games',

  onBrokenLinks: 'throw',

  // `.md` files (including specs/) are parsed as CommonMark so HTML comments and
  // angle-bracket placeholders work; `.mdx` files keep full MDX.
  markdown: {
    format: 'detect',
  },

  i18n: {
    defaultLocale: 'en',
    locales: ['en'],
  },

  presets: [
    [
      'classic',
      {
        docs: {
          routeBasePath: '/',
          sidebarPath: './sidebars.ts',
          editUrl: 'https://github.com/Daguma/nd-christmas-games/tree/main/apps/docs/',
        },
        blog: false,
        theme: {
          customCss: './src/css/custom.css',
        },
      } satisfies Preset.Options,
    ],
  ],

  plugins: [
    [
      // Publishes the SDD specs (repository `specs/` folder) under /specs.
      '@docusaurus/plugin-content-docs',
      {
        id: 'specs',
        path: '../../specs',
        routeBasePath: 'specs',
        sidebarPath: './sidebars-specs.ts',
        editUrl: 'https://github.com/Daguma/nd-christmas-games/tree/main/specs/',
      },
    ],
  ],

  themeConfig: {
    colorMode: {
      respectPrefersColorScheme: true,
    },
    navbar: {
      title: '🎄 Christmas Games',
      items: [
        {type: 'docSidebar', sidebarId: 'guide', position: 'left', label: 'Guide'},
        {type: 'docSidebar', sidebarId: 'specs', docsPluginId: 'specs', position: 'left', label: 'Specs'},
        {href: 'https://github.com/Daguma/nd-christmas-games', label: 'GitHub', position: 'right'},
      ],
    },
    footer: {
      style: 'dark',
      copyright: `nd-christmas-games © ${new Date().getFullYear()}`,
    },
    prism: {
      theme: prismThemes.github,
      darkTheme: prismThemes.dracula,
      additionalLanguages: ['java', 'bash'],
    },
  } satisfies Preset.ThemeConfig,
};

export default config;

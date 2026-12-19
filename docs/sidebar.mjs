const root = "rexbattlepass";

export const rexbattlepass = {
  label: "RexBattlePass",
  items: [
    { label: "Overview", slug: root },
    {
      label: "Getting started",
      items: [
        { label: "Installation", slug: `${root}/getting-started/installation` },
        { label: "Requirements", slug: `${root}/getting-started/requirements` },
      ],
    },
    {
      label: "Configuration",
      items: [
        { label: "Settings", slug: `${root}/configuration/overview` },
        { label: "Seasons and rewards", slug: `${root}/configuration/seasons` },
        { label: "Challenges", slug: `${root}/configuration/challenges` },
      ],
    },
    {
      label: "Guides",
      items: [
        { label: "Premium and web stores", slug: `${root}/guides/premium` },
        { label: "Networks and MySQL", slug: `${root}/guides/networks` },
        { label: "Other plugins", slug: `${root}/guides/integrations` },
      ],
    },
    {
      label: "Reference",
      items: [
        { label: "Commands", slug: `${root}/reference/commands` },
        { label: "Permissions", slug: `${root}/reference/permissions` },
        { label: "Placeholders", slug: `${root}/reference/placeholders` },
        { label: "Developer API", slug: `${root}/reference/api` },
      ],
    },
  ],
};

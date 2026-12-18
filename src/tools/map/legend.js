// The map's legend. Edit freely: add, rename or recolour feature types and factions here, then reload the page.
// Each feature type's colour fills its shapes (semi-transparent); each faction's colour draws the outline.
// `id`s are what map-edits.json stores and what the mod reads (MapEdits.FEATURES), so rename an id only on purpose.

const FEATURE_TYPES = [
  { id: 'capital',    name: 'Capital',     color: '#ffd23f' },
  { id: 'castle',     name: 'Castle',      color: '#e63946' },
  { id: 'town',       name: 'Town',        color: '#ff7eb6' },
  { id: 'village',    name: 'Village',     color: '#b8e04a' },
  { id: 'settlement', name: 'Settlement',  color: '#a47551' },
  { id: 'outpost',    name: 'Outpost',     color: '#22c1d6' },
  { id: 'dungeon',    name: 'Dungeon',     color: '#2b2d42' },
  { id: 'temple',     name: 'Shrine', color: '#f8f8f8' },
  { id: 'camp',       name: 'Camp',        color: '#ff9f1c' },
  { id: 'ruin',       name: 'Ruin',        color: '#8a8f98' },
  { id: 'mine',       name: 'Mine',        color: '#6d597a' },
  { id: 'landmark',   name: 'Landmark',    color: '#ffffff' },
];

// Faction ids match the mod's factions (dev.saintsandsins.Faction).
const FACTIONS = [
  { id: 'none',              name: 'Unaligned',          color: '#9aa0a6' },
  { id: 'sons_of_st_george', name: 'Sons of St. George', color: '#e8dcb0' },
  { id: 'ashen',             name: 'The Ashen',          color: '#d0703a' },
  { id: 'mishi',             name: 'Mishi',              color: '#a45ad0' },
  { id: 'aquillar',          name: 'Aquillar',           color: '#4f8fe8' },
  { id: 'wheel',             name: 'The Wheel',          color: '#4fc27a' },
  { id: 'contested',         name: 'Contested',          color: '#ff3b3b' },
];

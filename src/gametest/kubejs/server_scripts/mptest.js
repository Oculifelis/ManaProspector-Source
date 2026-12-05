// Dev-only check script. Copied into run/client/kubejs/server_scripts/ by runClient when -PwithKubeJS is set;
// the kubejsScriptApplied GameTest reads the result. KubeJS 2101 (1.21.1): replaceInput, a plain shapeless
// recipe and a tag add.
ServerEvents.recipes(event => {
  event.replaceInput({ id: 'manaprospector:manasteel_prospector' }, 'minecraft:glass_pane', 'minecraft:tinted_glass')
  event.shapeless('minecraft:diamond', ['manaprospector:terrasteel_prospector']).id('kubejs:mptest_terrasteel_to_diamond')
})
ServerEvents.tags('item', event => {
  event.add('kubejs_test:prospectors', 'manaprospector:terrasteel_prospector')
})

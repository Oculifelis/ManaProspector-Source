// Dev-only check script. Copied into run-gametest/kubejs/server_scripts/ by runGameTestServer when -PwithKubeJS is
// set; the kubejsScriptApplied GameTest reads the result. KubeJS 6 (1.20.1) has no recipe schemas, so this uses
// replaceInput, a plain shapeless recipe and a tag add.
ServerEvents.recipes(event => {
  event.replaceInput({ id: 'manaprospector:manasteel_prospector' }, 'minecraft:glass_pane', 'minecraft:tinted_glass')
  event.shapeless('minecraft:diamond', ['manaprospector:terrasteel_prospector']).id('kubejs:mptest_terrasteel_to_diamond')
})
ServerEvents.tags('item', event => {
  event.add('kubejs_test:prospectors', 'manaprospector:terrasteel_prospector')
})

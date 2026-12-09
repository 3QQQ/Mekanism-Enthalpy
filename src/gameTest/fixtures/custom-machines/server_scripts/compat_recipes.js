ServerEvents.recipes(event => {
    const oxygen = { chemical: 'mekanism:oxygen', amount: 10 }
    const hydrogen = { id: 'mekanism:hydrogen', amount: 7 }
    const cobble = { item: 'minecraft:cobblestone' }
    event.custom({type: 'mketestcustom:item', input: cobble, output: {id: 'minecraft:stone'}})
    event.custom({type: 'mketestcustom:inject', item_input: cobble, chemical_input: oxygen, output: {id: 'minecraft:gravel'}, per_tick_usage: false})
    event.custom({type: 'mketestcustom:combine', main_input: cobble, extra_input: {item: 'minecraft:sand'}, output: {id: 'minecraft:clay'}})
    event.custom({type: 'mketestcustom:saw', input: {item: 'minecraft:oak_log'}, main_output: {id: 'minecraft:oak_planks'}, secondary_output: {id: 'minecraft:stick'}, secondary_chance: 1.0})
    event.custom({type: 'mketestcustom:oxidize', input: cobble, output: hydrogen})
    event.custom({type: 'mketestcustom:crystal', input: oxygen, output: {id: 'minecraft:clay_ball'}})
    event.custom({type: 'mketestcustom:chemical', input: oxygen, output: hydrogen})
    event.custom({type: 'mketestcustom:fluid', input: {fluid: 'minecraft:water', amount: 100}, output: {id: 'mekanism:brine', amount: 75}})
})

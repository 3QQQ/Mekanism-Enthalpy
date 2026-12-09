MekanismCustomMachines.registerMachines(event => {
    const power = machine => {
        machine.energy(100, 16000)
        machine.ticks(40)
    }
    const chemical = machine => {
        power(machine)
        machine.maxChemical(1000)
    }
    event.itemToItem('mketestcustom:item', power)
    event.itemChemicalToItem('mketestcustom:inject', chemical)
    event.combiner('mketestcustom:combine', power)
    event.sawmill('mketestcustom:saw', power)
    event.itemToChemical('mketestcustom:oxidize', chemical)
    event.chemicalToItem('mketestcustom:crystal', chemical)
    event.chemicalToChemical('mketestcustom:chemical', chemical)
    event.fluidToFluid('mketestcustom:fluid', machine => {
        power(machine)
        machine.maxFluid(2000)
    })
})

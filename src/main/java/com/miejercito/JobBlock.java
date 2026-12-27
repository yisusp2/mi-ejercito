package com.miejercito;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Mesa de oficio: como con los aldeanos, quien la reclama toma ese oficio y trabaja en ella. */
public class JobBlock extends Block {
    public final CitizenEntity.Job job;

    public JobBlock(CitizenEntity.Job job, BlockBehaviour.Properties properties) {
        super(properties);
        this.job = job;
    }
}

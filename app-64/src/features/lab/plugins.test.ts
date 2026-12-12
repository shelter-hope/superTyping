import { describe, expect, it, vi } from 'vitest';
import { boidsPlugin, labRegistry, visibleLabPlugins } from './registry';
import { defaultBoidParams } from './boids';
import { acoPlugin, pheromoneTotal, stepAco, createAco, defaultAcoParams, tourLength, CITY_COUNT } from './aco';
import { createGenetic, defaultGeneticParams, geneticPlugin, stepGenetic } from './genetic';
import { createPso, defaultPsoParams, psoPlugin, stepPso } from './pso';

type LabGraphics = Parameters<typeof acoPlugin.draw>[0];

/** 构造可链式调用的 Pixi 图形替身，覆盖各算法 draw 的绘制分支 */
function createGraphics(): LabGraphics {
  const graphics = {
    clear: vi.fn(),
    moveTo: vi.fn(),
    lineTo: vi.fn(),
    stroke: vi.fn(),
    circle: vi.fn(),
    fill: vi.fn(),
  };
  graphics.moveTo.mockReturnValue(graphics);
  graphics.lineTo.mockReturnValue(graphics);
  graphics.stroke.mockReturnValue(graphics);
  graphics.circle.mockReturnValue(graphics);
  graphics.fill.mockReturnValue(graphics);
  return graphics as unknown as LabGraphics;
}

describe('lab catalog', () => {
  it('hides disabled algorithms and keeps the server order', () => {
    const plugins = [{ id: 'boids' }, { id: 'pso' }, { id: 'ant-colony' }];
    expect(visibleLabPlugins(plugins, ['ant-colony', 'boids']).map((plugin) => plugin.id)).toEqual(['ant-colony', 'boids']);
    expect(visibleLabPlugins(plugins, null)).toEqual(plugins);
  });
});

describe('lab plugins', () => {
  it('keeps a seeded PSO reproducible and does not lose the best fitness', () => {
    const first = createPso({ ...defaultPsoParams, count: 30 }, 7, 800, 480);
    const second = createPso({ ...defaultPsoParams, count: 30 }, 7, 800, 480);
    const before = first.bestFit;
    stepPso(first, { ...defaultPsoParams, count: 30 }, 800, 480);
    stepPso(second, { ...defaultPsoParams, count: 30 }, 800, 480);
    expect(first.particles.map((particle) => [particle.x, particle.y])).toEqual(second.particles.map((particle) => [particle.x, particle.y]));
    const after = stepPso(first, { ...defaultPsoParams, count: 30 }, 800, 480);
    expect(after.bestFitness).toBeGreaterThanOrEqual(before);
    expect(first.particles).toHaveLength(30);
  });

  it('keeps twenty cities and lowers pheromone when a step evaporates', () => {
    const state = createAco({ ...defaultAcoParams, ants: 12 }, 7, 800, 480);
    expect(state.cities).toHaveLength(CITY_COUNT);
    const before = pheromoneTotal(state);
    const metrics = stepAco(state, { ...defaultAcoParams, ants: 12 });
    expect(state.ants).toHaveLength(12);
    expect(pheromoneTotal(state)).toBeLessThan(before);
    expect(metrics.bestLength).toBeGreaterThanOrEqual(0);
    expect(Number.isFinite(metrics.pheromone)).toBe(true);
  });

  it('keeps the genetic population stable and does not lose the elite fitness', () => {
    const params = { ...defaultGeneticParams, population: 20, elitism: 2 };
    const first = createGenetic(params, 7);
    const second = createGenetic(params, 7);
    const before = Math.max(...first.people.map((person) => person.fitness));
    stepGenetic(first, params);
    stepGenetic(second, params);
    expect(first.people.map((person) => person.genes)).toEqual(second.people.map((person) => person.genes));
    const after = stepGenetic(first, params);
    expect(first.people).toHaveLength(20);
    expect(after.bestFitness).toBeGreaterThanOrEqual(before);
  });

  it('完成一轮蚁群回路并绘制信息素网络', () => {
    const params = { ...defaultAcoParams, ants: 6 };
    const state = createAco(params, 3, 800, 480);
    expect(tourLength(state, [0, 1, 2])).toBeGreaterThan(0);

    for (let round = 0; round < CITY_COUNT; round += 1) stepAco(state, params);

    expect(state.bestTour).toHaveLength(CITY_COUNT);
    expect(state.lastMean).toBeGreaterThan(0);
    const graphics = createGraphics();
    acoPlugin.draw(graphics, state, params);
    expect(graphics.circle).toHaveBeenCalled();
    expect(graphics.stroke).toHaveBeenCalled();
  });

  it('蚁群尚未完成回路时只绘制城市点', () => {
    const params = { ...defaultAcoParams, ants: 2 };
    const state = createAco(params, 5, 800, 480);
    const graphics = createGraphics();

    acoPlugin.draw(graphics, state, params);

    expect(graphics.circle).toHaveBeenCalledTimes(CITY_COUNT);
  });

  it('粒子数不匹配时直接返回指标，最优可被刷新', () => {
    const params = { ...defaultPsoParams, count: 10 };
    const state = createPso(params, 7, 800, 480);
    const mismatch = stepPso(state, { ...params, count: 12 }, 800, 480);
    expect(mismatch.bestFitness).toBe(state.bestFit);

    state.bestFit = -1;
    state.bestX = -1;
    state.bestY = -1;
    const improved = stepPso(state, params, 800, 480);
    expect(improved.bestFitness).toBeGreaterThan(-1);
  });

  it('绘制 PSO 粒子、峰与全局最优', () => {
    const state = createPso(defaultPsoParams, 7, 800, 480);
    const graphics = createGraphics();

    psoPlugin.draw(graphics, state, defaultPsoParams);

    expect(graphics.circle).toHaveBeenCalled();
    expect(graphics.stroke).toHaveBeenCalled();
    expect(graphics.fill).toHaveBeenCalled();
  });

  it('绘制遗传算法种群与精英标记', () => {
    const params = { ...defaultGeneticParams, population: 20 };
    const state = createGenetic(params, 7);
    const graphics = createGraphics();

    geneticPlugin.draw(graphics, state, params);

    expect(graphics.circle).toHaveBeenCalled();
    expect(graphics.fill).toHaveBeenCalled();
  });

  it('本地目录包含四类实验插件，鸟群可创建、推进与绘制', () => {
    expect(labRegistry.map((plugin) => plugin.id)).toEqual(['boids', 'pso', 'ant-colony', 'genetic']);

    const params = { ...defaultBoidParams, count: 10 };
    const state = boidsPlugin.create(params, 3, 400, 300);
    boidsPlugin.onPointer?.(state, { x: 12, y: 34, mode: 'repel' });
    expect(state.field.pointer).toEqual({ x: 12, y: 34, mode: 'repel' });

    const metrics = boidsPlugin.step(state, params, 400, 300);
    expect(metrics.clusters).toBeGreaterThan(0);

    const graphics = createGraphics();
    boidsPlugin.draw(graphics, state, params);
    expect(graphics.circle).toHaveBeenCalled();
  });
});

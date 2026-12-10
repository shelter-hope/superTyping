/**
 * 兼容入口：后端 DTO 类型已按域拆分到 ./user、./game-record、./stats、./dict、./chat、./ai、./admin、./game-config。
 * 保留本文件统一再导出，避免一次性改动 40+ 个既有引用点；新增代码请直接引用具体域文件。
 */

export * from './user';
export * from './game-record';
export * from './stats';
export * from './dict';
export * from './chat';
export * from './ai';
export * from './admin';
export * from './game-config';

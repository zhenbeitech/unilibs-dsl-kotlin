package tech.zhenbei.unilibs.dsl.api.port

/**
 * 引擎自有权限码命名空间：宿主传输层（@RequiresPermission 切面）引用本常量。
 * 码值归引擎所有，宿主角色注册表只做引用——引擎拆出时码随引擎走。
 */
object DslPermissionCodes {

    /**
     * 页面/表单/模板/物料的编排写权限
     */
    const val DVML_WRITE = "dvml:write"
}

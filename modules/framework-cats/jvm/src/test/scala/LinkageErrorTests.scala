package weaver
package framework
package test

import weaver.internals.Reflection

// An object whose parent is missing at runtime must fail like any other broken
// suite, with an Exception, not with the LinkageError that cats-effect treats
// as fatal.
object LinkageErrorTests extends SimpleIOSuite {

  trait MissingParent
  object Orphan extends MissingParent

  private val orphan = Orphan.getClass.getName.stripSuffix("$")
  private val parent = classOf[MissingParent].getName

  /** Defines the orphan itself and refuses its parent. */
  private class HidingLoader(parentLoader: ClassLoader)
      extends ClassLoader(parentLoader) {
    override def loadClass(name: String, resolve: Boolean): Class[_] =
      if (name == parent) throw new ClassNotFoundException(name)
      else if (name == orphan + "$") {
        val bytes = classBytes(name)
        defineClass(name, bytes, 0, bytes.length)
      } else super.loadClass(name, resolve)

    private def classBytes(name: String): Array[Byte] = {
      val file  = parentLoader.getResource(name.replace('.', '/') + ".class")
      val conn  = file.openConnection()
      val bytes = new Array[Byte](conn.getContentLength)
      val in    = new java.io.DataInputStream(conn.getInputStream)
      try in.readFully(bytes)
      finally in.close()
      bytes
    }
  }

  // Called outside IO: before the fix, the LinkageError would stop the runtime
  // running this very suite.
  pureTest("a suite whose parent is missing fails with an Exception") {
    val loader = new HidingLoader(getClass.getClassLoader)
    try {
      Reflection.loadModule(orphan, loader)
      failure("the orphan loaded")
    } catch {
      case e: Throwable =>
        expect.all(
          !e.isInstanceOf[LinkageError],
          e.getMessage.contains(orphan),
          e.getCause.isInstanceOf[NoClassDefFoundError]
        )
    }
  }
}

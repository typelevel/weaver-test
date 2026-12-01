package weaver
package internals

import scala.reflect.ClassTag
import scala.util.control.NoStackTrace

import org.portablescala.reflect.Reflect

private[weaver] object Reflection {

  private[weaver] def loadConstructor[A, C](
      qualifiedName: String,
      loader: ClassLoader)(
      implicit A: ClassTag[A],
      C: ClassTag[C]): A => C = {
    val found = linking(qualifiedName) {
      Reflect.lookupInstantiatableClass(qualifiedName, loader)
    }
    found match {
      case None =>
        throw new Exception(s"Could not find class $qualifiedName")
          with NoStackTrace
      case Some(cls) => cls.getConstructor(A.runtimeClass) match {
          case None =>
            val message =
              s"${cls.runtimeClass} is a class. It should either be an object, or have a constructor that takes a single parameter of type ${A.runtimeClass.getName()}"
            throw new Exception(message) with scala.util.control.NoStackTrace
          case Some(cst) => (a: A) => cast[C](cst.newInstance(a))
        }
    }
  }

  private[weaver] def cast[T](any: Any)(
      implicit T: ClassTag[T]): T = any match {
    case suite if T.runtimeClass.isInstance(suite) =>
      suite.asInstanceOf[T]
    case other =>
      throw new Exception(
        s"$other is not an instance of ${T.runtimeClass.getName()}")
        with NoStackTrace
  }

  private[weaver] def loadModule(
      qualifiedName: String,
      loader: ClassLoader): Any = {
    val moduleName = qualifiedName + "$"

    val found = linking(moduleName) {
      Reflect.lookupLoadableModuleClass(moduleName, loader)
    }
    found match {
      case None =>
        throw new Exception(s"Could not load object $moduleName")
          with NoStackTrace
      case Some(cls) => linking(moduleName)(cls.loadModule())
    }
  }

  /**
   * A class that loads but cannot be linked, such as a suite whose parent class
   * is missing from the classpath, fails with a LinkageError. Effect runtimes
   * treat that as fatal and stop, which leaves the build tool waiting for
   * results that never come. It is a broken suite, not a broken JVM, so it
   * fails the suite instead.
   */
  private def linking[A](name: String)(load: => A): A =
    try load
    catch {
      case e: LinkageError =>
        throw new Exception(s"Could not load $name: $e", e)
    }

}
